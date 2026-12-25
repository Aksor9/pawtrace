package org.pawtrace.core.domain.range

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.pawtrace.core.domain.outing.OutingBench
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.testing.contract.Samples
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class RangeBookTest {
    private fun check(test: suspend OutingBench.() -> Unit) = runTest { OutingBench().setUp().test() }

    private val OutingBench.book get() = RangeBook(outings, positions, track, subjects, settings)

    private suspend fun OutingBench.report(id: OutingId? = null) = assertNotNull(book.report(id).first())

    private suspend fun OutingBench.testOfNala() = report().animals.getValue(nala.id)

    /** The collar stays, and the user goes 100 metres away every minute. */
    private suspend fun OutingBench.goAway(
        minutes: Int,
        reception: (minute: Int) -> Reception = { Reception(snr = 5f, rssi = -90, hopsAway = 0) },
    ) = repeat(minutes) { minute ->
        walk(toEastM = 100.0 * minute)
        hear(nala, toEastM = 0.0) { it.copy(reception = reception(minute)) }
        clock.advanceBy(1.minutes)
    }

    @Test
    fun `it says how far each position was heard, and how well`() =
        check {
            outings.start(outing)
            goAway(minutes = 11) { Reception(snr = 5f - it, rssi = -80 - 5 * it, hopsAway = 0) }
            val test = testOfNala()
            assertEquals(List(11) { 100 * it }, test.heard.map { it.distanceM.roundToInt() })
            val farthest = assertNotNull(test.farthest)
            assertEquals(1_000.0, farthest.distanceM, 0.5)
            assertEquals(-130, farthest.rssi)
            assertEquals(-5f, farthest.snr)
            assertEquals(Samples.PLACE, farthest.collar)
            assertEquals(Samples.START + 10.minutes, farthest.time)
            // As strong as the signal meter can say, and as weak.
            assertEquals(listOf(1f, 0f), listOf(test.heard.first(), farthest).map { it.level })
            assertEquals(0 to 0, test.repeated to test.unknown)
        }

    @Test
    fun `the signal of another node, or of an unknown one, does not count`() =
        check {
            outings.start(outing)
            goAway(minutes = 6) { minute ->
                val direct = Reception(snr = 5f, rssi = -90, hopsAway = 0)
                when (minute) {
                    1 -> direct.copy(hopsAway = 2)
                    2 -> direct.copy(hopsAway = null)
                    3 -> direct.copy(rssi = null)
                    else -> direct
                }
            }
            val test = testOfNala()
            assertEquals(3, test.heard.size)
            assertEquals(1, test.repeated)
            assertEquals(2, test.unknown)
        }

    @Test
    fun `without knowing where the user or the collar was, there is no distance`() =
        check {
            outings.start(outing)
            goAway(minutes = 3)
            // The phone knew nothing for hours, and the collar goes on.
            clock.advanceBy(3.hours)
            hear(nala, toEastM = 0.0) { it.copy(reception = Reception(5f, -90, 0)) }
            clock.advanceBy(1.hours)
            // The collar has not seen the sky for hours, and sends the last place that it knew.
            walk(toEastM = 0.0)
            hear(nala, toEastM = 0.0) {
                it.copy(reception = Reception(5f, -90, 0), fixTime = clock.now() - 2.hours)
            }
            val test = testOfNala()
            assertEquals(3, test.heard.size)
            assertEquals(2, test.unknown)
        }

    @Test
    fun `an impossible position is not the record, and an old one of the node database is not heard`() =
        check {
            outings.start(outing)
            goAway(minutes = 5) { Reception(5f, -90, 0) }
            walk(toEastM = 500.0)
            hear(nala, toEastM = 90_000.0) { it.copy(reception = Reception(5f, -90, 0)) }
            clock.advanceBy(1.minutes)
            hear(nala, toEastM = 0.0) { it.copy(reception = Reception(5f, -90, 0), source = PositionSource.NODEDB) }
            val test = testOfNala()
            assertEquals(400.0, assertNotNull(test.farthest).distanceM, 0.5)
            assertEquals(1, test.unknown)
        }

    @Test
    fun `it counts the whole outing and all its animals, although the activity does not`() =
        check {
            outings.start(outing)
            goAway(minutes = 6)
            outings.edit(outing.copy(cut = OutingCut(from = Samples.START + 3.minutes, subjects = setOf(nala.id))))
            val report = report()
            assertEquals(setOf(nala.id, luna.id), report.animals.keys)
            assertEquals(
                6,
                report.animals
                    .getValue(nala.id)
                    .heard.size,
            )
            assertEquals(RangeTest(), report.animals[luna.id])
        }

    @Test
    fun `without saying which outing, it is the last one`() =
        check {
            assertNull(book.report(null).first())
            outings.start(outing)
            outings.finish(outing.id, Samples.START + 1.hours)
            val later = Outing(OutingId("2"), "Moncayo", Samples.START + 2.hours, subjects = setOf(nala.id))
            outings.start(later)
            assertEquals("Moncayo", report().outing.name)
            assertEquals("Ordesa", report(outing.id).outing.name)
            assertNull(book.report(OutingId("3")).first())
        }

    @Test
    fun `the level is that of the signal meter`() =
        check {
            settings.set(Defaults.SEARCH_SIGNAL_WEAK_DBM, -120)
            settings.set(Defaults.SEARCH_SIGNAL_STRONG_DBM, -80)
            outings.start(outing)
            // Below the noise, the packet is as weak as its signal to noise ratio says.
            goAway(minutes = 1) { Reception(snr = -10f, rssi = -100, hopsAway = 0) }
            assertEquals(0.25f, testOfNala().heard.single().level)
        }

    @Test
    fun `each band says the usual signal, and the empty ones are not there`() {
        val heard =
            listOf(20 to -80, 90 to -84, 110 to -90, 150 to -120, 199 to -94, 410 to -110).map { (distance, rssi) ->
                val snr = if (distance < 400) rssi / 10f else null
                HeardAt(Samples.START, Samples.PLACE, Samples.PLACE, distance.toDouble(), rssi, snr, level = 0.5f)
            }
        val bands = RangeTest(heard).bands(widthM = 100.0)
        assertEquals(listOf(0.0 to 100.0, 100.0 to 200.0, 400.0 to 500.0), bands.map { it.fromM to it.untilM })
        assertEquals(listOf(2, 3, 1), bands.map { it.heard.size })
        // One bad packet does not change what is usual.
        assertEquals(listOf(-82.0, -94.0, -110.0), bands.map { it.rssi })
        assertEquals(listOf(-8.2, -9.4, null), bands.map { band -> band.snr?.let { Math.round(it * 10) / 10.0 } })
        assertThrows<IllegalArgumentException> { RangeTest(heard).bands(widthM = 0.0) }
        assertNull(RangeTest().farthest)
    }
}
