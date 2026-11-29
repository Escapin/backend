package features.auth

import com.auth0.jwt.JWT
import common.ApiException
import features.users.UserRepository
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.junit.Assume.assumeTrue
import security.JwtService
import java.time.Duration
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Tests d'intégration (vraie base, schéma de database/init.sql). Ignorés si TEST_DB_URL n'est pas défini. */
class SessionServiceTest {

    private lateinit var database: R2dbcDatabase
    private lateinit var userRepository: UserRepository
    private lateinit var service: SessionService

    @BeforeTest
    fun setUp() {
        val url = System.getenv("TEST_DB_URL")
        assumeTrue("TEST_DB_URL not set: database tests skipped", !url.isNullOrBlank())

        database = R2dbcDatabase.connect(url = url!!)
        userRepository = UserRepository(database)
        service = SessionService(SessionRepository(database), JWT_SERVICE)
    }

    @Test
    fun `opened session is active and tokens point to it`() = runBlocking {
        val userId = newUser()

        val tokens = service.open(userId, "Pixel 8")

        val access = JWT_SERVICE.verifier.verify(tokens.accessToken)
        assertEquals(userId.toString(), access.subject)
        assertTrue(service.isActive(access.sid(), userId))
        assertEquals(15 * 60L, tokens.expiresIn)
    }

    @Test
    fun `refresh rotates the token and keeps the session`() = runBlocking {
        val userId = newUser()
        val first = service.open(userId, null)

        val second = service.refresh(first.refreshToken)

        assertNotEquals(first.refreshToken, second.refreshToken)
        assertEquals(JWT.decode(first.accessToken).sid(), JWT.decode(second.accessToken).sid())
        // Le nouveau jeton fonctionne à son tour.
        service.refresh(second.refreshToken)
        Unit
    }

    @Test
    fun `reusing a consumed refresh token revokes the whole session`() = runBlocking {
        val userId = newUser()
        val stolen = service.open(userId, null)
        val legit = service.refresh(stolen.refreshToken)

        assertInvalidRefresh { service.refresh(stolen.refreshToken) }

        // Le jeton légitime ne marche plus non plus, et l'access token est coupé.
        assertInvalidRefresh { service.refresh(legit.refreshToken) }
        assertFalse(service.isActive(JWT.decode(legit.accessToken).sid(), userId))
    }

    @Test
    fun `expired refresh token is refused`() = runBlocking {
        val shortLived = SessionService(SessionRepository(database), JWT_SERVICE, refreshTokenLifetime = Duration.ofSeconds(-1))
        val tokens = shortLived.open(newUser(), null)

        assertInvalidRefresh { shortLived.refresh(tokens.refreshToken) }
    }

    @Test
    fun `unknown refresh token is refused`() = runBlocking {
        assertInvalidRefresh { service.refresh("forged-token") }
        assertInvalidRefresh { service.refresh("") }
    }

    @Test
    fun `logout revokes only the current session`() = runBlocking {
        val userId = newUser()
        val phone = service.open(userId, "phone")
        val tablet = service.open(userId, "tablet")

        service.revoke(JWT.decode(phone.accessToken).sid(), userId)

        assertFalse(service.isActive(JWT.decode(phone.accessToken).sid(), userId))
        assertInvalidRefresh { service.refresh(phone.refreshToken) }
        assertTrue(service.isActive(JWT.decode(tablet.accessToken).sid(), userId))
    }

    @Test
    fun `a user cannot revoke the session of another user`() = runBlocking {
        val victim = newUser()
        val victimSession = JWT.decode(service.open(victim, null).accessToken).sid()

        service.revoke(victimSession, newUser())

        assertTrue(service.isActive(victimSession, victim))
    }

    @Test
    fun `logout everywhere revokes every session of the user`() = runBlocking {
        val userId = newUser()
        val phone = service.open(userId, "phone")
        val tablet = service.open(userId, "tablet")

        service.revokeAll(userId)

        assertInvalidRefresh { service.refresh(phone.refreshToken) }
        assertInvalidRefresh { service.refresh(tablet.refreshToken) }
    }

    private suspend fun assertInvalidRefresh(block: suspend () -> Unit) {
        val error = assertFailsWith<ApiException> { block() }
        assertEquals(HttpStatusCode.Unauthorized, error.status)
        assertEquals("invalid_refresh_token", error.code)
    }

    private suspend fun newUser(): Long {
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        return userRepository.create("s_$id", "$id@example.com", "argon2-hash", null, null).id
    }

    private fun com.auth0.jwt.interfaces.DecodedJWT.sid() = getClaim("sid").asLong()

    private companion object {
        val JWT_SERVICE = JwtService("test-secret-that-is-at-least-32-bytes", "test-issuer", "test-audience")
    }
}
