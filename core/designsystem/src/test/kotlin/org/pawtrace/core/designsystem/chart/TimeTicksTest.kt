package org.pawtrace.core.designsystem.chart

import org.junit.Test
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TimeTicksTest {
    private val start = Instant.parse("2026-07-04T08:17:20Z")

    private fun ticks(
        minutes: Int,
        most: Int,
        zone: String = "UTC",
    ) = timeTicks(start..start + minutes.minutes, most, ZoneId.of(zone)).map { it.toString().substring(11, 16) }

    @Test
    fun `they are round hours`() {
        assertEquals(listOf("08:30", "09:00", "09:30", "10:00"), ticks(minutes = 110, most = 4))
        assertEquals(listOf("09:00", "10:00", "11:00", "12:00", "13:00"), ticks(minutes = 5 * 60, most = 6))
        assertEquals(listOf("08:18", "08:19"), ticks(minutes = 2, most = 3))
        assertEquals(emptyList(), ticks(minutes = 110, most = 0))
    }

    @Test
    fun `they are round in the zone of the phone`() {
        // Half an hour ahead of the others: 14:00 there is 08:30 in Greenwich.
        assertEquals(listOf("08:30", "10:30", "12:30"), ticks(minutes = 5 * 60, most = 3, "Asia/Kolkata"))
    }

    @Test
    fun `there are never too many`() {
        repeat(500) { seed ->
            val random = Random(seed)
            val length = random.nextInt(0, 400_000).seconds
            val most = random.nextInt(1, 9)
            val found = timeTicks(start..start + length, most, ZoneId.of("Europe/Madrid"))
            assertTrue(found.size <= most, "Seed $seed: ${found.size} of $most in $length")
            if (length > 2.hours && most > 2) assertTrue(found.isNotEmpty(), "Seed $seed: none in $length")
        }
    }
}
