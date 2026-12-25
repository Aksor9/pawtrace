package org.pawtrace.core.domain.device

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class LocationPaceTest {
    @Test
    fun `each use has its pace, from the fastest to the slowest`() {
        val paces = LocationUse.entries.map { LocationPace.of(it, AppSettings.DEFAULT) }
        val expected =
            listOf(
                LocationPace(1.seconds),
                LocationPace(5.seconds),
                LocationPace(10.seconds),
                LocationPace(10.seconds, 10),
            )
        assertEquals(expected, paces)
    }

    @Test
    fun `the user can change it`() {
        val settings = checkNotNull(AppSettings.DEFAULT.with(Defaults.LOC_MAP_INTERVAL_SEC, 30).getOrNull())
        assertEquals(LocationPace(30.seconds), LocationPace.of(LocationUse.MAP, settings))
    }

    @Test
    fun `a pace needs time and a distance that makes sense`() {
        assertThrows<IllegalArgumentException> { LocationPace(Duration.ZERO) }
        assertThrows<IllegalArgumentException> { LocationPace(1.seconds, minDistanceM = -1) }
    }
}
