package security

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import java.time.Duration
import java.time.Instant

class JwtService(
    secret: String,                              //le secret n'est utilisable que pendant la création de l'objet
    private val issuer: String,
    private val audience: String,
    private val accessTokenLifetime: Duration = Duration.ofMinutes(15),
) {
    // création de l'outil de signature avec le secret comme clé , réutilisé car ne change pas
    private val algorithm = Algorithm.HMAC256(secret)

    // construction d'un vérificateur avec des règles
    val verifier: JWTVerifier = JWT.require(algorithm)
        .withIssuer(issuer)                     // l'émetteur est un "issuer"
        .withAudience(audience)     // l'audience doit être audience
        .build()                                // vérifie automatiquement la signature et l'expiration

    fun generateAccessToken(userId: Long, sessionId: Long): String {
        val now = Instant.now()
        return JWT.create()
            .withIssuer(issuer)
            .withAudience(audience)
            .withSubject(userId.toString())
            .withClaim("sid", sessionId)    // id de la session
            .withIssuedAt(now)                             // date de création
            .withExpiresAt(now.plus(accessTokenLifetime))   // à partir de maintenant + 15m
            .sign(algorithm)                                // assemble le header, playload et la signature
    }
}