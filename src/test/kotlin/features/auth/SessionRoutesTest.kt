package features.auth

import features.users.UserRepository
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.config.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import plugins.AUTH_JWT
import plugins.accessToken
import plugins.configureRateLimiting
import plugins.configureSerialization
import plugins.configureStatusPages
import security.JwtService
import security.currentUser
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Protection des routes par l'access token, logout et refresh via HTTP. */
class SessionRoutesTest {

    @Test
    fun `protected route without token is a 401 problem`() = withApp(UNREACHABLE) {
        val response = client.get("/protected")

        assertProblem(response, HttpStatusCode.Unauthorized, "invalid_access_token")
        assertTrue(response.headers[HttpHeaders.WWWAuthenticate].orEmpty().startsWith("Bearer"))
    }

    @Test
    fun `forged or expired token is a 401`() = withApp(UNREACHABLE) {
        val forged = JwtService("another-secret-that-is-long-enough!", "test-issuer", "test-audience").generateAccessToken(1, 1)
        assertProblem(client.get("/protected") { bearerAuth(forged) }, HttpStatusCode.Unauthorized, "invalid_access_token")
        assertProblem(client.get("/protected") { bearerAuth("not-a-jwt") }, HttpStatusCode.Unauthorized, "invalid_access_token")
    }

    @Test
    fun `valid token with the database down is a 503, not a 401`() = withApp(UNREACHABLE) {
        val token = JWT_SERVICE.generateAccessToken(1, 1)

        assertProblem(client.get("/protected") { bearerAuth(token) }, HttpStatusCode.ServiceUnavailable, "database_unavailable")
    }

    @Test
    fun `logout cuts the access token and the refresh token immediately`() {
        val database = testDatabase() ?: return
        val sessions = SessionService(SessionRepository(database), JWT_SERVICE)
        val tokens = runBlocking { sessions.open(newUser(database), "Pixel 8") }

        withApp(database) {
            assertEquals(HttpStatusCode.OK, client.get("/protected") { bearerAuth(tokens.accessToken) }.status)

            assertEquals(HttpStatusCode.NoContent, client.delete("/sessions/current") { bearerAuth(tokens.accessToken) }.status)

            assertProblem(client.get("/protected") { bearerAuth(tokens.accessToken) }, HttpStatusCode.Unauthorized, "invalid_access_token")
            assertProblem(refresh(tokens.refreshToken), HttpStatusCode.Unauthorized, "invalid_refresh_token")
        }
    }

    @Test
    fun `refresh returns new tokens that open protected routes`() {
        val database = testDatabase() ?: return
        val sessions = SessionService(SessionRepository(database), JWT_SERVICE)
        val tokens = runBlocking { sessions.open(newUser(database), null) }

        withApp(database) {
            val response = refresh(tokens.refreshToken)
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("no-store", response.headers[HttpHeaders.CacheControl])

            val newAccess = Json.parseToJsonElement(response.bodyAsText()).jsonObject["accessToken"]!!.jsonPrimitive.content
            assertEquals(HttpStatusCode.OK, client.get("/protected") { bearerAuth(newAccess) }.status)
        }
    }

    private suspend fun ApplicationTestBuilder.refresh(refreshToken: String) = client.post("/sessions/refresh") {
        contentType(ContentType.Application.Json)
        setBody("""{"refreshToken":"$refreshToken"}""")
    }

    private fun withApp(database: R2dbcDatabase, block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        environment { config = MapApplicationConfig() }
        val sessions = SessionService(SessionRepository(database), JWT_SERVICE)
        application {
            configureSerialization()
            configureStatusPages()
            configureRateLimiting()
            authentication { accessToken("test", JWT_SERVICE, sessions) }
            routing {
                sessionRoutes(sessions)
                authenticate(AUTH_JWT) {
                    get("/protected") { call.respondText(call.currentUser().userId.toString()) }
                }
            }
        }
        block()
    }

    private suspend fun assertProblem(response: HttpResponse, status: HttpStatusCode, code: String) {
        assertEquals(status, response.status)
        assertEquals(code, Json.parseToJsonElement(response.bodyAsText()).jsonObject["code"]?.jsonPrimitive?.content)
    }

    private fun testDatabase(): R2dbcDatabase? =
        System.getenv("TEST_DB_URL")?.takeIf { it.isNotBlank() }?.let { R2dbcDatabase.connect(url = it) }

    private suspend fun newUser(database: R2dbcDatabase): Long {
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        return UserRepository(database).create("r_$id", "$id@example.com", "argon2-hash", null, null).id
    }

    private companion object {
        val JWT_SERVICE = JwtService("test-secret-that-is-at-least-32-bytes", "test-issuer", "test-audience")

        // Port 1 : connexion refusée immédiatement.
        val UNREACHABLE = R2dbcDatabase.connect(url = "r2dbc:postgresql://u:p@localhost:1/escapin")
    }
}
