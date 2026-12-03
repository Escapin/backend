package features.auth.github

import common.UnauthorizedException
import features.auth.GithubExchangeRequest
import features.auth.token.TokenIssuer
import io.ktor.http.HttpHeaders
import io.ktor.server.application.log
import io.ktor.server.auth.OAuthAccessTokenResponse
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import plugins.AUTH_GITHUB

fun Route.githubRoutes(
    githubService: GithubService,
    tokenIssuer: TokenIssuer,
    appRedirectUri: String,
) {
    val loginCodes = LoginCodeStore()

    route("/github") {
        authenticate(AUTH_GITHUB) {
            get { }

            get("/callback") {
                val principal = call.principal<OAuthAccessTokenResponse.OAuth2>()
                if (principal == null) {
                    call.respondRedirect("$appRedirectUri?error=oauth_failed")
                    return@get
                }

                try {
                    val userId = githubService.loginWithGithub(principal.accessToken)
                    val code = loginCodes.issue(userId)
                    call.response.header(HttpHeaders.CacheControl, "no-store")
                    call.respondRedirect("$appRedirectUri?code=$code")

                } catch (e: Exception) {
                    call.application.log.error("GitHub login failed", e)
                    call.respondRedirect("$appRedirectUri?error=login_failed")
                }
            }
        }

        post("/exchange") {
            val request = call.receive<GithubExchangeRequest>()
            val userId = loginCodes.consume(request.code)
                ?: throw UnauthorizedException("invalid_login_code", "The login code is invalid, expired or already used.")
            val tokens = tokenIssuer.open(userId, request.deviceName)

            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respond(tokens)
        }
    }
}
