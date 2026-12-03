package features.auth

import common.UnauthorizedException
import features.auth.google.GoogleAuthService
import features.auth.session.LoginCodeStore
import features.auth.token.TokenIssuer
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.ratelimit.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import plugins.RateLimits

fun Route.authRoutes(
    authService: AuthService,
    googleAuthService: GoogleAuthService,
    tokenIssuer: TokenIssuer,
    loginCodes: LoginCodeStore,
    appRedirectUri: String,
) {
    route("/auth") {
        rateLimit(RateLimits.OAUTH) {
            googleAuthRoute(googleAuthService)

            authenticate("github") {
                get("/github") { }

                get("/github/callback") {
                    val principal = call.principal<OAuthAccessTokenResponse.OAuth2>()
                    if (principal == null) {
                        call.respondRedirect("$appRedirectUri?error=oauth_failed")
                        return@get
                    }

                    try {
                        val userId = authService.loginWithGithub(principal.accessToken)
                        // Code à usage unique (60 s), jamais les jetons eux-mêmes dans l'URL.
                        val code = loginCodes.issue(userId)
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        call.respondRedirect("$appRedirectUri?code=$code")

                    } catch (e: Exception) {
                        call.application.log.error("GitHub login failed", e)
                        call.respondRedirect("$appRedirectUri?error=login_failed")
                    }
                }
            }

            post("/github/exchange") {
                val request = call.receive<GithubExchangeRequest>()
                val userId = loginCodes.consume(request.code)
                    ?: throw UnauthorizedException("invalid_login_code", "The login code is invalid, expired or already used.")
                val tokens = tokenIssuer.open(userId, request.deviceName)

                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respond(tokens)
            }
        }
    }
}

/** `POST /auth/google`, séparée pour être testable sans le provider OAuth GitHub. */
fun Route.googleAuthRoute(googleAuthService: GoogleAuthService) {
    post("/google") {
        val request = call.receive<GoogleAuthRequest>()
        val response = googleAuthService.login(request)

        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(response)
    }
}
