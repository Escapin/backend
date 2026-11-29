package plugins

import common.ProblemDetail
import common.respondProblem
import features.auth.SessionService
import io.ktor.client.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.ktor.util.AttributeKey
import io.ktor.util.StatelessHmacNonceManager
import security.JwtService
import security.UserPrincipal

/** Nom du provider à mettre autour de toute route qui exige un utilisateur connecté. */
const val AUTH_JWT = "auth-jwt"

fun Application.configureSecurity(httpClient: HttpClient, jwtService: JwtService, sessionService: SessionService) {
    val config = environment.config
    val secret = config.property("jwt.secret").getString()
    val githubClientId = config.property("OAuth2.github.client-id").getString()
    val githubClientSecret = config.property("OAuth2.github.client-secret").getString()
    val githubRedirectUri = config.property("OAuth2.github.redirect-uri").getString()

    authentication {
        accessToken(config.property("jwt.realm").getString(), jwtService, sessionService)

        oauth("github") {
            urlProvider = { githubRedirectUri }
            providerLookup = {
                OAuthServerSettings.OAuth2ServerSettings(
                    name = "github",
                    authorizeUrl = "https://github.com/login/oauth/authorize",
                    accessTokenUrl = "https://github.com/login/oauth/access_token",
                    clientId = githubClientId,
                    clientSecret = githubClientSecret,
                    defaultScopes = listOf("read:user", "user:email"),
                    requestMethod = HttpMethod.Post,
                    nonceManager = StatelessHmacNonceManager(secret.toByteArray(), timeoutMillis = 600_000),
                )
            }
            client = httpClient
        }
    }
}

/**
 * Access token valide = signature + issuer + audience + expiration (JwtService.verifier)
 * ET session encore active en base : un logout ou un compte supprimé coupe l'accès immédiatement.
 */
fun AuthenticationConfig.accessToken(jwtRealm: String, jwtService: JwtService, sessionService: SessionService) {
    jwt(AUTH_JWT) {
        realm = jwtRealm
        verifier(jwtService.verifier)

        validate { credential ->
            val userId = credential.payload.subject?.toLongOrNull()
            val sessionId = credential.payload.getClaim(JwtService.SESSION_CLAIM).asLong()
                ?: return@validate null
            if (userId == null) return@validate null

            val active = try {
                sessionService.isActive(sessionId, userId)
            } catch (e: Exception) {
                // Ktor transformerait l'erreur en 401 : l'app déconnecterait l'utilisateur pour une base en panne.
                attributes.put(SessionCheckFailure, e)
                return@validate null
            }
            if (active) UserPrincipal(userId, sessionId) else null
        }

        // Absent, expiré, falsifié ou session révoquée : même réponse. Le client tente un refresh, sinon reconnexion.
        challenge { _, _ ->
            // Base injoignable : StatusPages répond 503, pas 401.
            call.attributes.getOrNull(SessionCheckFailure)?.let { throw it }

            call.response.header(HttpHeaders.WWWAuthenticate, "Bearer realm=\"$jwtRealm\", error=\"invalid_token\"")
            call.respondProblem(
                ProblemDetail(
                    title = HttpStatusCode.Unauthorized.description,
                    status = HttpStatusCode.Unauthorized.value,
                    detail = "The access token is missing, invalid or expired.",
                    code = "invalid_access_token",
                )
            )
        }
    }
}

private val SessionCheckFailure = AttributeKey<Exception>("SessionCheckFailure")
