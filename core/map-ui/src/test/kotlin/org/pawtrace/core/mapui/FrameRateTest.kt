package org.pawtrace.core.mapui

import org.junit.Test
import kotlin.test.assertEquals

class FrameRateTest {
    private val rate = FrameRate()

    private fun List<Double>.averages() = mapNotNull(rate::add)

    @Test
    fun `one average for each second`() {
        assertEquals(listOf(60, 60), List(122) { 60.0 }.averages())
    }

    @Test
    fun `a slow frame takes the time of many`() {
        // 45 frames in 0.75 seconds, and one more that takes a quarter of a second.
        assertEquals(listOf(46), (List(45) { 60.0 } + 4.0).averages())
    }

    @Test
    fun `the time in which nothing moves does not count`() {
        assertEquals(listOf(30), (List(16) { 30.0 } + 0.5 + List(15) { 30.0 }).averages())
    }
}
