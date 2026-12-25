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
        assertEquals(listOf(1.seconds, 5.seconds, 10.seconds).map(::LocationPace), paces)
    }

    @Test
    fun `the user can change it`() {
        val settings = checkNotNull(AppSettings.DEFAULT.with(Defaults.LOC_MAP_INTERVAL_SEC, 30).getOrNull())
        assertEquals(LocationPace(30.seconds), LocationPace.of(LocationUse.MAP, settings))
    }

    @Test
    fun `a pace needs time`() {
        assertThrows<IllegalArgumentException> { LocationPace(Duration.ZERO) }
    }
}
