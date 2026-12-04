package features.auth.session

import features.auth.LoginRequest
import features.auth.RefreshRequest
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.ratelimit.*
import io.ktor.server.request.receive
import io.ktor.server.response.*
import io.ktor.server.routing.*
import plugins.AUTH_JWT
import plugins.RateLimits
import security.currentUser

fun Route.sessionRoutes(sessionService: SessionService) {
    route("/sessions") {
        // Connexion par e-mail + mot de passe : crée une session (un appareil).
        rateLimit(RateLimits.LOGIN) {
            post {
                val request = call.receive<LoginRequest>()
                val tokens = sessionService.login(request)

                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respond(HttpStatusCode.Created, tokens)
            }
        }

        // Public : l'access token est justement expiré quand l'app appelle cette route.
        rateLimit(RateLimits.REFRESH) {
            post("/refresh") {
                val request = call.receive<RefreshRequest>()
                val tokens = sessionService.refresh(request)

                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respond(HttpStatusCode.OK, tokens)
            }

            post("/logout") {
                val request = call.receive<RefreshRequest>()
                sessionService.logoutWithRefreshToken(request)
                call.respond(HttpStatusCode.NoContent)
            }
        }

        authenticate(AUTH_JWT) {
            // Logout de cet appareil : la session est révoquée.
            delete("/current") {
                sessionService.logout(call.currentUser().sessionId)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
