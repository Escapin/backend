package features.auth

import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.ratelimit.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import plugins.AUTH_JWT
import plugins.RateLimits
import security.currentUser

fun Route.sessionRoutes(sessionService: SessionService) {
    route("/sessions") {
        // Public : l'access token est justement expiré quand l'app appelle cette route.
        rateLimit(RateLimits.REFRESH) {
            post("/refresh") {
                val request = call.receive<RefreshRequest>()
                val tokens = sessionService.refresh(request.refreshToken)

                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respond(tokens)
            }
        }

        authenticate(AUTH_JWT) {
            // Logout de cet appareil : la session est révoquée, son access token et son refresh token ne passent plus.
            delete("/current") {
                val user = call.currentUser()
                sessionService.revoke(user.sessionId, user.userId)
                call.respond(HttpStatusCode.NoContent)
            }

            // Logout de tous les appareils.
            delete {
                sessionService.revokeAll(call.currentUser().userId)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
