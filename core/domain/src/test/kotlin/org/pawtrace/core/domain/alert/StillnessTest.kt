package org.pawtrace.core.domain.alert

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.alert.AlertBench.Companion.common
import org.pawtrace.core.domain.freshness.Pace
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.testing.contract.Samples
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** An animal that does not move, far from the user: 20 minutes inside 15 metres, at more than 200 (NF-02). */
class StillnessTest {
    private val rule = AlertRule.Immobile(common("immobile"))
    private val random = Random(seed = 1)

    private fun away(
        distanceM: Double,
        bearingDeg: Double = 90.0,
        from: LatLonE7 = Samples.PLACE,
    ) = Geodesy.destination(from, bearingDeg, distanceM)

    /** Luna has been there for this number of minutes, and says it once per minute. */
    private fun AlertBench.stay(
        minutes: Int,
        distanceM: Double = 500.0,
        change: (PositionFix) -> PositionFix = { it },
    ): List<AlertPhase> =
        List(minutes) {
            clock.advanceBy(1.minutes)
            hearAt(away(distanceM), change)
        }

    private fun AlertBench.details() =
        records.values
            .single()
            .event.details

    @Test
    fun `it warns once the time has passed, and says since when and how far`() {
        val bench = AlertBench(rule)
        assertTrue(AlertPhase.ACTIVE !in bench.stay(minutes = 20))
        val start = Samples.START + 1.minutes
        assertEquals(AlertPhase.ACTIVE, bench.stay(minutes = 1).single())
        assertEquals(AlertDetails.Stillness(start, distanceM = 500), bench.details())
        bench.stay(minutes = 60)
        assertEquals(1, bench.changes.size)
    }

    @Test
    fun `an animal that rests next to the user is fine`() {
        val bench = AlertBench(rule)
        assertEquals(setOf(AlertPhase.PENDING, AlertPhase.INACTIVE), bench.stay(minutes = 60, distanceM = 20.0).toSet())
        assertTrue(bench.changes.isEmpty())
    }

    @Test
    fun `the noise of the GPS is not a movement, and neither is one wrong position`() {
        val bench = AlertBench(rule)
        val collar = away(500.0)
        val phases =
            List(21) { minute ->
                bench.clock.advanceBy(1.minutes)
                val error = if (minute == 12) 150.0 else random.nextDouble(12.0)
                bench.hearAt(away(error, random.nextDouble(360.0), from = collar))
            }
        assertEquals(AlertPhase.ACTIVE, phases.last())
    }

    @Test
    fun `an animal that walks is not still, and one that starts to walk ends the alert`() {
        val bench = AlertBench(rule)
        repeat(60) { minute ->
            bench.clock.advanceBy(1.minutes)
            bench.hearAt(500 + minute * 10)
        }
        assertTrue(bench.changes.isEmpty())

        bench.stay(minutes = 21, distanceM = 1_100.0)
        assertTrue(
            bench.records.values
                .single()
                .event.isActive,
        )
        assertEquals(AlertPhase.ACTIVE, bench.stay(minutes = 1, distanceM = 1_150.0).single())
        assertEquals(AlertPhase.INACTIVE, bench.stay(minutes = 1, distanceM = 1_190.0).single())
        assertFalse(
            bench.records.values
                .single()
                .event.isActive,
        )
    }

    @Test
    fun `nobody knows what it did while it had no signal`() {
        val bench = AlertBench(rule)
        bench.stay(minutes = 11)
        bench.clock.advanceBy(20.minutes)
        assertTrue(AlertPhase.ACTIVE !in bench.stay(minutes = 20))
        assertEquals(AlertPhase.ACTIVE, bench.stay(minutes = 1).single())
    }

    @Test
    fun `a collar that speaks every 15 minutes is enough`() {
        val bench = AlertBench(rule)
        bench.animals = listOf(bench.watched(bench.luna, Pace(15.minutes, isKnown = true)))
        val phases =
            List(3) {
                bench.clock.advanceBy(15.minutes)
                bench.hearAt(away(500.0))
            }
        assertEquals(listOf(AlertPhase.PENDING, AlertPhase.PENDING, AlertPhase.ACTIVE), phases)
    }

    @Test
    fun `without a place for the user nobody knows whether it is far`() {
        val bench = AlertBench(rule)
        bench.user = null
        assertEquals(AlertPhase.PAUSED, bench.stay(minutes = 21).last())
        // Unless the distance does not matter.
        bench.rules = listOf(rule.copy(minDistanceFromUserM = 0))
        assertEquals(AlertPhase.ACTIVE, bench.look())
        assertNull((bench.details() as AlertDetails.Stillness).distanceM)
    }

    @Test
    fun `when the user arrives, the alert ends`() {
        val bench = AlertBench(rule)
        bench.stay(minutes = 21)
        bench.user = bench.place(away(310.0))
        assertEquals(AlertPhase.ACTIVE, bench.look())
        bench.user = bench.place(away(330.0))
        assertEquals(AlertPhase.INACTIVE, bench.look())
    }

    @Test
    fun `an old position says nothing about now`() {
        val bench = AlertBench(rule)
        bench.stay(minutes = 20)
        assertEquals(AlertPhase.PAUSED, bench.wait(30.minutes))
    }

    @Test
    fun `positions that say little do not count`() {
        val vague = AlertBench(rule)
        // An error of 500 metres.
        assertEquals(setOf(AlertPhase.PAUSED), vague.stay(minutes = 30) { it.copy(pdop = 100.0) }.toSet())
        val old = AlertBench(rule)
        assertEquals(
            setOf(AlertPhase.PAUSED),
            old.stay(minutes = 30) { it.copy(source = PositionSource.NODEDB) }.toSet(),
        )
        // The collar was still, but on another animal.
        val borrowed = AlertBench(rule)
        borrowed.stay(minutes = 20) { it.copy(subjectId = Samples.subject("Kira").id) }
        assertEquals(AlertPhase.PENDING, borrowed.stay(minutes = 2).last())
    }

    @Test
    fun `the numbers are those of the rule or, without them, those of the settings`() {
        val own = AlertBench(rule.copy(radiusM = 100, duration = 5.minutes, minDistanceFromUserM = 50))
        List(6) { minute ->
            own.clock.advanceBy(1.minutes)
            own.hearAt(if (minute % 2 == 0) 60 else 140)
        }.also { assertEquals(AlertPhase.ACTIVE, it.last()) }

        val global = AlertBench(rule)
        global.settings =
            AppSettings.decode(
                mapOf(
                    Defaults.ALERT_IMMOBILE_DURATION_MIN.key to "5",
                    Defaults.ALERT_IMMOBILE_MIN_DISTANCE_FROM_USER_M.key to "50",
                ),
            )
        assertEquals(AlertPhase.ACTIVE, global.stay(minutes = 6, distanceM = 60.0).last())
    }

    @Test
    fun `it says that the time is doubtful`() {
        val bench = AlertBench(rule)
        bench.stay(minutes = 21) { it.copy(timeApproximate = true) }
        assertEquals(true, (bench.details() as AlertDetails.Stillness).isTimeApproximate)
    }

    @Test
    fun `only the rules that look back need the past`() {
        val settings = AlertBench().settings
        assertEquals(20.minutes, rule.reach(settings))
        assertEquals(
            90.seconds,
            AlertRule.Speed(common(), thresholdKmh = 20, sustainedFor = 90.seconds).reach(settings),
        )
        assertEquals(0.minutes, AlertRule.LeashDistance(common()).reach(settings))
    }
}
