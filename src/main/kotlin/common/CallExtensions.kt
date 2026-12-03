package common

import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal

// renvoie l'id de l'utilisateur connecté, lu dans son token
fun ApplicationCall.userId(): Long {
    val principal = principal<JWTPrincipal>()
        ?: throw UnauthorizedException("INVALID_ACCESS_TOKEN", "Session expirée ou invalide")
    return principal.payload.subject?.toLongOrNull()
        ?: throw UnauthorizedException("INVALID_ACCESS_TOKEN", "Session expirée ou invalide")
}
