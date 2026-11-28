package features.auth

import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.http.*
import io.ktor.server.response.respond
import plugins.RateLimits

fun Route.sessionRoutes(authService: AuthService) {
    route("/sessions") {
        rateLimit(RateLimits.LOGIN) {
            post {
                // 1. recevoir le LoginRequest
                val request = call.receive<LoginRequest>()

                // 2. appeler authService.login(...)
                val tokens = authService.login(request)
                // 3. ajouter l'en-tête no-store
                call.response.header(HttpHeaders.CacheControl, "no-store")
                // 4. répondre 201 avec le TokenResponse
                call.respond(HttpStatusCode.Created, tokens)
            }
        }
    }
}