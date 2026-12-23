package org.pawtrace.core.testing

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class FakesTest {
    @Test
    fun `the clock moves only on demand`() {
        val start = Instant.parse("2026-05-01T08:00:00Z")
        val clock = FakeClock(start)
        assertEquals(start, clock.now())
        clock.advanceBy(30.seconds)
        assertEquals(start + 30.seconds, clock.now())
        clock.setTo(start)
        assertEquals(start, clock.now())
    }

    @Test
    fun `every dispatcher is the same one`() {
        val dispatchers = TestDispatcherProvider()
        assertSame(dispatchers.main, dispatchers.io)
        assertSame(dispatchers.main, dispatchers.default)
    }
}
