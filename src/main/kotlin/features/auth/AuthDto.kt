package features.auth

import features.users.UserResponse
import kotlinx.serialization.Serializable

/** 1er appel : [idToken] seul. Si `registration_required`, le client renvoie le même token + [pseudo] + [cguAccepted]. */
@Serializable
data class GoogleAuthRequest(
    val idToken: String,
    val pseudo: String? = null,
    val cguAccepted: Boolean? = null,
    val deviceName: String? = null,
) {
    override fun toString() = "GoogleAuthRequest(pseudo=$pseudo, cguAccepted=$cguAccepted, deviceName=$deviceName, idToken=<redacted>)"
}

/** Code à usage unique reçu dans la redirection `escapin://auth?code=…` après la connexion GitHub. */
@Serializable
data class GithubExchangeRequest(
    val code: String,
    val deviceName: String? = null,
) {
    override fun toString() = "GithubExchangeRequest(deviceName=$deviceName, code=<redacted>)"
}

@Serializable
data class RefreshRequest(
    val refreshToken: String,
) {
    override fun toString() = "RefreshRequest(refreshToken=<redacted>)"
}

/** [expiresIn] : durée de vie de l'access token en secondes. */
@Serializable
data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
) {
    override fun toString() = "TokenResponse(expiresIn=$expiresIn, accessToken=<redacted>, refreshToken=<redacted>)"
}

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
    val user: UserResponse,
) {
    constructor(tokens: TokenResponse, user: UserResponse) :
        this(tokens.accessToken, tokens.refreshToken, tokens.expiresIn, user)

    override fun toString() = "AuthResponse(user=$user, expiresIn=$expiresIn, accessToken=<redacted>, refreshToken=<redacted>)"
}
