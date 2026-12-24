package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ReconnectDelayTest {
    private val withoutJitter = assertNotNull(AppSettings.DEFAULT.with(Defaults.CONN_RECONNECT_JITTER, 0.0).getOrNull())

    @Test
    fun `each wait is longer than the last one, up to the maximum`() {
        val waits = (1..7).map { withoutJitter.reconnectDelay(it) }
        assertEquals(listOf(1, 2, 4, 8, 16, 20, 20).map { it.seconds }, waits)
        assertEquals(20.seconds, withoutJitter.reconnectDelay(failures = 10_000))
    }

    @Test
    fun `the jitter spreads the waits, but never beyond the maximum`() {
        val random = Random(seed = 7)
        val second = List(1000) { AppSettings.DEFAULT.reconnectDelay(failures = 2, random) }
        assertTrue(second.all { it in 1600.milliseconds..2400.milliseconds })
        assertTrue(second.max() - second.min() > 700.milliseconds)
        assertTrue(List(1000) { AppSettings.DEFAULT.reconnectDelay(failures = 50, random) }.all { it <= 20.seconds })
    }

    @Test
    fun `the user decides the values`() {
        val slow = assertNotNull(withoutJitter.with(Defaults.CONN_RECONNECT_MIN_DELAY_MS, 10_000).getOrNull())
        val impatient = assertNotNull(slow.with(Defaults.CONN_RECONNECT_MAX_DELAY_MS, 5000).getOrNull())
        assertEquals(10.seconds, slow.reconnectDelay(failures = 1))
        assertEquals(5.seconds, impatient.reconnectDelay(failures = 1))
    }

    /** RF-CON-06, with an attempt of 10 s that fails, and 6 s to connect once the gateway answers. */
    @Test
    fun `it notices in time that the gateway is near again`() {
        val random = Random(seed = 7)
        val times =
            List(2000) {
                val awayFor = 5.seconds + 1800.seconds * random.nextDouble()
                timeToConnect(awayFor, random) + 6.seconds
            }.sorted()
        assertTrue(times[times.size * 95 / 100] < 30.seconds, "p95 is ${times[times.size * 95 / 100]}")
    }

    private fun timeToConnect(
        awayFor: Duration,
        random: Random,
    ): Duration {
        var now = Duration.ZERO
        var failures = 0
        while (true) {
            // The attempt that is running when the gateway comes back finds it.
            if (now + 10.seconds > awayFor) return (now - awayFor).coerceAtLeast(Duration.ZERO)
            now += 10.seconds + AppSettings.DEFAULT.reconnectDelay(++failures, random)
        }
    }
}
