package features.auth

import features.auth.session.LoginCodeStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LoginCodeStoreTest {

    private var now = Instant.parse("2026-01-01T10:00:00Z")
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }
    private val store = LoginCodeStore(ttl = Duration.ofSeconds(60), clock = clock)

    @Test
    fun `code gives the user once`() {
        val code = store.issue(42)

        assertEquals(42L, store.consume(code))
        assertNull(store.consume(code))
    }

    @Test
    fun `expired code is refused`() {
        val code = store.issue(42)
        now = now.plusSeconds(61)

        assertNull(store.consume(code))
    }

    @Test
    fun `unknown or blank code is refused`() {
        store.issue(42)

        assertNull(store.consume("forged"))
        assertNull(store.consume(""))
    }
}
