package features.media

import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*

/**
 * Id de l'utilisateur connecté, lu dans le JWT.
 *
 * ⚠️ À confirmer avec la personne qui fait l'auth : le nom du claim n'existe pas encore dans le code
 * (AuthService est en TODO). On accepte le claim "userId" ou, à défaut, le "sub" numérique.
 * Quand l'auth sera finie, déplacer cette fonction dans `security/` ou `common/` et la partager.
 */
fun ApplicationCall.currentUserId(): Long {
    val payload = principal<JWTPrincipal>()?.payload ?: throw MediaUnauthorizedException()
    return payload.getClaim("userId").asLong()
        ?: payload.subject?.toLongOrNull()
        ?: throw MediaUnauthorizedException()
}
