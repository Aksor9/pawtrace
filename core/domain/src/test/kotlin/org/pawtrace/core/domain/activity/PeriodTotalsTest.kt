package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.settings.WeekStart
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class PeriodTotalsTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val calendar = ActivityCalendar(WeekStart.MONDAY, madrid)

    private fun outing(
        at: Instant,
        distanceM: Double,
        gainM: Double? = null,
        movingTime: Duration = 1.hours,
        level: QualityLevel = QualityLevel.HIGH,
        speedKmh: Double? = null,
    ) = AnimalOuting(
        Outing(OutingId("$at"), "Walk", at, at + 2.hours),
        ActivityStats(
            distanceM,
            movingTime = movingTime,
            maxSpeedKmh = speedKmh,
            climb = gainM?.let { Climb(it, 0.0, 0.0, it) },
            quality = DataQuality(level = level),
        ),
    )

    private fun at(text: String) = Instant.parse(text)

    @Test
    fun `the totals are the sum of the outings, whatever the period`() {
        val random = Random(seed = 7)
        val now = at("2026-12-25T12:00:00Z")
        val outings =
            List(400) {
                outing(
                    at = now - random.nextLong(1, 60 * 24 * 900).minutes,
                    distanceM = random.nextDouble(20_000.0),
                    gainM = random.nextDouble(900.0).takeIf { random.nextInt(4) > 0 },
                    movingTime = random.nextInt(300).minutes,
                    level = QualityLevel.entries.random(random),
                )
            }
        PeriodKind.entries.forEach { kind ->
            val totals = outings.totalsPer(kind, calendar, now)
            assertEquals(400, totals.sumOf { it.outings })
            assertEquals(outings.sumOf { it.stats.distanceM }, totals.sumOf { it.distanceM }, absoluteTolerance = 1e-3)
            val gain = outings.sumOf { it.stats.climb?.gainM ?: 0.0 }
            assertEquals(gain, totals.sumOf { it.gainM ?: 0.0 }, absoluteTolerance = 1e-3)
            val moving = outings.sumOf { it.stats.movingTime.inWholeMinutes }
            assertEquals(moving, totals.sumOf { it.movingTime.inWholeMinutes })
            assertEquals(outings.count { it.stats.quality.level == QualityLevel.LOW }, totals.sumOf { it.poorOutings })
            // Each outing is in its period, and there is no period without its own place.
            totals.zip(totals.drop(1)).forEach { (one, next) ->
                assertEquals(calendar.next(kind, one.start), next.start)
            }
            totals.forEach { period ->
                val end = calendar.next(kind, period.start)
                val inside =
                    outings.filter {
                        val day = LocalDate.ofInstant(java.time.Instant.parse("${it.outing.startedAt}"), madrid)
                        day >= period.start && day < end
                    }
                assertEquals(inside.size, period.outings, "$kind of ${period.start}")
            }
        }
    }

    @Test
    fun `the day is that of the user, and so is the first day of the week`() {
        // Sunday 1 March 2026 in Madrid, although it is still Saturday in Greenwich.
        val night = outing(at("2026-02-28T23:30:00Z"), 1_000.0)
        val now = at("2026-03-02T12:00:00Z")

        fun starts(
            kind: PeriodKind,
            weekStart: WeekStart = WeekStart.MONDAY,
        ) = listOf(night).totalsPer(kind, ActivityCalendar(weekStart, madrid), now).map { "${it.start}" to it.outings }
        assertEquals(listOf("2026-03-01" to 1), starts(PeriodKind.MONTH))
        assertEquals(listOf("2026-02-23" to 1, "2026-03-02" to 0), starts(PeriodKind.WEEK))
        assertEquals(listOf("2026-03-01" to 1), starts(PeriodKind.WEEK, WeekStart.SUNDAY))
        assertEquals(listOf("2026-01-01" to 1), starts(PeriodKind.YEAR))
    }

    @Test
    fun `without outings there is the current period, and without altitudes there is no climb`() {
        val now = at("2026-03-02T12:00:00Z")
        val empty = emptyList<AnimalOuting>().totalsPer(PeriodKind.WEEK, calendar, now)
        assertEquals(listOf(PeriodTotals(LocalDate.of(2026, 3, 2))), empty)
        val flat = listOf(outing(now, 10.0), outing(now, 20.0)).totalsPer(PeriodKind.YEAR, calendar, now).single()
        assertNull(flat.gainM)
        assertEquals(30.0, flat.distanceM)
        val months = listOf(outing(now, 10.0)).totalsPer(PeriodKind.MONTH, calendar, now, atLeast = 3)
        assertEquals(
            listOf("2026-01-01" to 0, "2026-02-01" to 0, "2026-03-01" to 1),
            months.map {
                "${it.start}" to
                    it.outings
            },
        )
        // The phone had a wrong time.
        val ahead = listOf(outing(now + 7.days, 10.0)).totalsPer(PeriodKind.WEEK, calendar, now)
        assertEquals(listOf(1), ahead.map { it.outings })
    }

    @Test
    fun `each record is of the first outing that did it`() {
        val start = Samples.START
        val far = outing(start, 9_000.0, gainM = 100.0)
        val same = outing(start + 1.days, 9_000.0, gainM = 640.0, speedKmh = 21.0)
        val fast = outing(start + 2.days, 500.0, speedKmh = 38.5)
        val all = listOf(fast, same, far)
        val expected =
            listOf(
                ActivityRecord(RecordKind.DISTANCE, 9_000.0, far),
                ActivityRecord(RecordKind.GAIN, 640.0, same),
                ActivityRecord(RecordKind.SPEED, 38.5, fast),
            )
        assertEquals(expected, all.records())
        // As if the user had deleted it.
        assertEquals(same, (all - far).records().first().by)
        assertTrue(listOf(outing(start, 0.0, gainM = 0.0)).records().isEmpty())
    }
}
