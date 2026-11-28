package plugins

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import common.UnauthorizedException
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import security.JwtService

fun Application.configureSecurity() {
    val config = environment.config
    val secret = config.property("jwt.secret").getString()
    val issuer = config.property("jwt.issuer").getString()
    val audience = config.property("jwt.audience").getString()
    val jwtRealm = config.property("jwt.realm").getString()

    authentication {
        jwt("auth-jwt") {
            realm = jwtRealm
            verifier(
                JWT.require(Algorithm.HMAC256(secret))
                    .withAudience(audience)
                    .withIssuer(issuer)
                    .build()
            )
            validate { credential ->
                if (credential.payload.audience.contains(audience)) JWTPrincipal(credential.payload) else null
            }
            challenge { _, _ ->
                throw UnauthorizedException("INVALID_ACCESS_TOKEN", "Session expirée ou invalide")
            }
        }
    }
}
/*
fun Application.configureSecurity(jwtService: JwtService) {
    val jwtRealm = environment.config.property("jwt.realm").getString()

    authentication {
        jwt("auth-jwt") {
            realm = jwtRealm
            verifier(jwtService.verifier)

            validate { credential ->
                val userId = credential.payload.subject
                val sessionId = credential.payload.getClaim("sid").asLong()
                if (userId != null && sessionId != null) {
                    JWTPrincipal(credential.payload)
                } else {
                    null
                }
            }

            challenge { _, _ ->
                throw UnauthorizedException("INVALID_ACCESS_TOKEN", "Session expirée ou invalide")
            }
        }
    }
}
*/