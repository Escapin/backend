package features.auth.session

import security.TokenHasher
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Codes à usage unique remis à l'app dans la redirection après un login par navigateur (GitHub).
 * Les jetons ne passent jamais dans une URL (historique, logs) : l'app échange le code via un POST.
 * En mémoire : perdu au redémarrage (sans gravité, 60 s de validité), ne marche qu'avec une seule instance.
 */
class LoginCodeStore(
    private val tokenHasher: TokenHasher = TokenHasher(),
    private val ttl: Duration = Duration.ofSeconds(60),
    private val clock: Clock = Clock.systemUTC(),
) {
    private data class Entry(val userId: Long, val expiresAt: Instant)

    // Clé = hash du code, comme pour les refresh tokens.
    private val codes = ConcurrentHashMap<String, Entry>()

    fun issue(userId: Long): String {
        purgeExpired()
        val code = tokenHasher.generate()
        codes[tokenHasher.hash(code)] = Entry(userId, clock.instant().plus(ttl))
        return code
    }

    /** Id utilisateur si le code est valide ; le code est supprimé dans tous les cas (usage unique). */
    fun consume(code: String): Long? {
        if (code.isBlank() || code.length > MAX_CODE_LENGTH) return null
        val entry = codes.remove(tokenHasher.hash(code)) ?: return null
        return entry.userId.takeIf { entry.expiresAt.isAfter(clock.instant()) }
    }

    private fun purgeExpired() {
        val now = clock.instant()
        codes.values.removeIf { !it.expiresAt.isAfter(now) }
    }

    private companion object {
        const val MAX_CODE_LENGTH = 256
    }
}
