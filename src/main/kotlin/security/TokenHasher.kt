package security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Jetons opaques (refresh token, code de login) : générés aléatoirement, stockés uniquement hashés. */
class TokenHasher {
    private val secureRandom = SecureRandom()

    /** 32 octets aléatoires (256 bits), en Base64 URL-safe pour passer sans souci dans un header ou une URL. */
    fun generate(): String {
        val bytes = ByteArray(TOKEN_SIZE_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    // SHA-256 suffit : le jeton est long et aléatoire, contrairement à un mot de passe (pas de brute force possible).
    // Déterministe : le même jeton donne toujours le même hash, ce qui permet de le retrouver en base.
    fun hash(token: String): String {
        require(token.isNotEmpty()) { "token can't be empty" }
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private companion object {
        const val TOKEN_SIZE_BYTES = 32
    }
}
