package org.pawtrace.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class PercentTest {
    @Test
    fun `a percentage is a part of a value`() {
        assertEquals(30.0, 10.percentOf(300.0))
        assertEquals(0.0, 0.percentOf(300.0))
        assertEquals(300.0, 100.percentOf(300.0))
    }

    @Test
    fun `a time is a percentage of a longer one`() {
        assertEquals(75, 45.minutes.asPercentOf(1.hours))
        assertEquals(100, 2.hours.asPercentOf(1.hours))
        assertEquals(0, (-1).minutes.asPercentOf(1.hours))
        assertEquals(100, Duration.ZERO.asPercentOf(Duration.ZERO))
    }
}
