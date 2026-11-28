package features.auth

import kotlinx.serialization.Serializable
@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
    val deviceName: String? = null,
)

@Serializable
data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
)