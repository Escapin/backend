package features.auth.token

import features.IssuedRefreshToken
import features.auth.TokenResponse
import security.JwtService

/**
 * Émet la paire access token (JWT, 15 min) + refresh token (opaque) pour un utilisateur déjà identifié.
 * Utilisé par toutes les méthodes de connexion (mot de passe, Google, GitHub) et par le refresh.
 */
class TokenIssuer(
    private val refreshTokenService: RefreshTokenService,
    private val jwtService: JwtService,
) {
    suspend fun open(userId: Long, deviceName: String?): TokenResponse =
        tokens(refreshTokenService.create(userId, deviceName))

    /** Rotation : l'ancien refresh token est révoqué, un nouveau est rendu. */
    suspend fun refresh(rawRefreshToken: String): TokenResponse =
        tokens(refreshTokenService.rotate(rawRefreshToken))

    private fun tokens(issued: IssuedRefreshToken) = TokenResponse(
        accessToken = jwtService.generateAccessToken(issued.userId, issued.sessionId),
        refreshToken = issued.rawToken,
        expiresIn = jwtService.accessTokenLifetime.seconds,
    )
}
