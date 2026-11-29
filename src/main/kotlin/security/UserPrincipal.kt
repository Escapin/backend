package security

import common.UnauthorizedException
import io.ktor.server.application.*
import io.ktor.server.auth.*

/** Utilisateur authentifié par l'access token : seule source fiable de l'id utilisateur dans une route protégée. */
data class UserPrincipal(val userId: Long, val sessionId: Long)

/** À appeler uniquement dans un bloc `authenticate(AUTH_JWT)`. */
fun ApplicationCall.currentUser(): UserPrincipal =
    principal<UserPrincipal>() ?: throw UnauthorizedException("invalid_access_token", "Authentication required.")
