package features.auth

import common.UnauthorizedException
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.http.*
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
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
        route("/refresh"){
            rateLimit(RateLimits.REFRESH) {
                post {

                    val request = call.receive<RefreshRequest>()

                    val tokens = authService.refresh(request)

                    call.response.header(HttpHeaders.CacheControl, "no-store")

                    call.respond(HttpStatusCode.OK, tokens)
                }
            }
        }

        authenticate("auth-jwt") {
            delete("/current") {
                val principal = call.principal<JWTPrincipal>()!!
                val sessionId = principal.payload.getClaim("sid").asLong()
                    ?: throw UnauthorizedException("INVALID_ACCESS_TOKEN", "Session expirée ou invalide")
                authService.logout(sessionId)
                call.respond(HttpStatusCode.NoContent)
            }
        }

        }
    }

