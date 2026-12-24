package org.pawtrace.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class DurationsTest {
    @Test
    fun `the median ignores the order and the extremes`() {
        assertEquals(60.seconds, listOf(60.seconds, 9_000.seconds, 59.seconds).median())
        assertEquals(45.seconds, listOf(60.seconds, 30.seconds).median())
        assertEquals(7.seconds, listOf(7.seconds).median())
        assertNull(emptyList<Duration>().median())
    }
}
