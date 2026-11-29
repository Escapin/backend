package security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JwtServiceTest {

    private val service = JwtService(SECRET, ISSUER, AUDIENCE)

    @Test
    fun `access token carries user and session and is accepted by the verifier`() {
        val decoded = service.verifier.verify(service.generateAccessToken(userId = 42, sessionId = 7))

        assertEquals("42", decoded.subject)
        assertEquals(7L, decoded.getClaim("sid").asLong())
        assertEquals(Duration.ofMinutes(15), Duration.between(decoded.issuedAtAsInstant, decoded.expiresAtAsInstant))
    }

    @Test
    fun `token signed with another secret is rejected`() {
        val forged = JwtService("another-secret-that-is-long-enough!", ISSUER, AUDIENCE).generateAccessToken(42, 7)

        assertFailsWith<JWTVerificationException> { service.verifier.verify(forged) }
    }

    @Test
    fun `expired token is rejected`() {
        val expired = JwtService(SECRET, ISSUER, AUDIENCE, accessTokenLifetime = Duration.ofSeconds(-1))
            .generateAccessToken(42, 7)

        assertFailsWith<JWTVerificationException> { service.verifier.verify(expired) }
    }

    @Test
    fun `token without session id is rejected`() {
        val noSession = JWT.create()
            .withIssuer(ISSUER)
            .withAudience(AUDIENCE)
            .withSubject("42")
            .withExpiresAt(Instant.now().plusSeconds(60))
            .sign(Algorithm.HMAC256(SECRET))

        assertFailsWith<JWTVerificationException> { service.verifier.verify(noSession) }
    }

    @Test
    fun `token for another audience is rejected`() {
        val otherAudience = JwtService(SECRET, ISSUER, "other-app").generateAccessToken(42, 7)

        assertFailsWith<JWTVerificationException> { service.verifier.verify(otherAudience) }
    }

    @Test
    fun `short secret is refused at startup`() {
        assertFailsWith<IllegalArgumentException> { JwtService("change-me", ISSUER, AUDIENCE) }
    }

    private companion object {
        const val SECRET = "test-secret-that-is-at-least-32-bytes"
        const val ISSUER = "https://escapin.app/"
        const val AUDIENCE = "escapin-app"
    }
}
