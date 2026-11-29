package features.auth

import common.UnauthorizedException
import org.slf4j.LoggerFactory
import security.JwtService
import security.TokenHasher
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * Sessions par appareil : access token JWT court (15 min) + refresh token opaque à usage unique (30 j glissants).
 * Utilisé par toutes les méthodes de connexion (Google, GitHub…) une fois l'utilisateur identifié.
 */
class SessionService(
    private val repository: SessionRepository,
    private val jwtService: JwtService,
    private val tokenHasher: TokenHasher = TokenHasher(),
    private val refreshTokenLifetime: Duration = Duration.ofDays(30),
) {
    suspend fun open(userId: Long, deviceName: String?): TokenResponse {
        val rawToken = tokenHasher.generate()
        val sessionId = repository.create(
            userId = userId,
            deviceName = cleanDeviceName(deviceName),
            tokenHash = tokenHasher.hash(rawToken),
            expiresAt = now().plus(refreshTokenLifetime),
        )
        return tokens(userId, sessionId, rawToken)
    }

    /** Rotation : l'ancien refresh token est consommé, un nouveau est rendu. La session (et `sid`) reste la même. */
    suspend fun refresh(rawToken: String): TokenResponse {
        if (rawToken.isBlank() || rawToken.length > MAX_TOKEN_LENGTH) throw invalidRefreshToken()

        val newToken = tokenHasher.generate()
        val now = now()
        return when (val rotation = repository.rotate(tokenHasher.hash(rawToken), tokenHasher.hash(newToken), now.plus(refreshTokenLifetime), now)) {
            is Rotation.Rotated -> tokens(rotation.userId, rotation.sessionId, newToken)
            is Rotation.Reused -> {
                log.warn("Refresh token reused: session {} of user {} revoked", rotation.sessionId, rotation.userId)
                throw invalidRefreshToken()
            }
            Rotation.Invalid -> throw invalidRefreshToken()
        }
    }

    suspend fun isActive(sessionId: Long, userId: Long): Boolean = repository.isActive(sessionId, userId)

    /** Idempotent : révoquer une session déjà révoquée ne fait rien. */
    suspend fun revoke(sessionId: Long, userId: Long) = repository.revoke(sessionId, userId, now())

    suspend fun revokeAll(userId: Long) = repository.revokeAll(userId, now())

    private fun tokens(userId: Long, sessionId: Long, refreshToken: String) = TokenResponse(
        accessToken = jwtService.generateAccessToken(userId, sessionId),
        refreshToken = refreshToken,
        expiresIn = jwtService.accessTokenLifetime.seconds,
    )

    private fun now() = OffsetDateTime.now(ZoneOffset.UTC)

    private fun cleanDeviceName(value: String?): String? =
        value?.filterNot(Char::isISOControl)?.trim()?.take(DEVICE_NAME_MAX_LENGTH)?.ifEmpty { null }

    // Même réponse dans tous les cas : ne révèle pas si le jeton a existé.
    private fun invalidRefreshToken() =
        UnauthorizedException("invalid_refresh_token", "The refresh token is invalid, expired or revoked. Sign in again.")

    private companion object {
        val log = LoggerFactory.getLogger(SessionService::class.java)
        const val DEVICE_NAME_MAX_LENGTH = 100
        const val MAX_TOKEN_LENGTH = 256
    }
}
