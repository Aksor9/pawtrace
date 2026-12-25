package org.pawtrace.core.domain.search

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class CollarSignalTest {
    private val thresholds = FreshnessThresholds(live = 2.minutes, stale = 5.minutes, lost = 15.minutes)

    /** One a minute, heard by the gateway without other nodes. */
    private fun heard(vararg rssi: Int): List<PositionFix> =
        rssi.mapIndexed { minute, value -> Samples.fix(minute).copy(reception = Reception(10f, value, 0)) }

    private fun of(fixes: List<PositionFix>) = signalOf(fixes, thresholds, AppSettings.DEFAULT)

    private fun directOf(fixes: List<PositionFix>) = assertIs<CollarSignal.Direct>(of(fixes))

    @Test
    fun `its level goes from hardly heard to next to the user`() {
        assertEquals(0f, directOf(heard(-140)).level)
        assertEquals(0.5f, directOf(heard(-105)).level)
        val close = directOf(heard(-130, -60))
        assertEquals(1f, close.level)
        assertEquals(true, close.isStrong)
        assertEquals(-60, close.rssi)
        assertEquals(Samples.fix(1).rxTime, close.heardAt)
    }

    @Test
    fun `below the noise it is weaker than what the RSSI says`() {
        val hidden = Samples.fix(0).copy(reception = Reception(snr = -15f, rssi = -105, hopsAway = 0))
        assertEquals(0.2f, directOf(listOf(hidden)).level)
        assertEquals(0.5f, directOf(listOf(hidden.copy(reception = Reception(null, -105, 0)))).level)
    }

    @Test
    fun `it says if the user gets closer or moves away`() {
        assertEquals(SignalTrend.CLOSER, directOf(heard(-110, -112, -108, -101, -99, -100)).trend)
        assertEquals(SignalTrend.FARTHER, directOf(heard(-100, -99, -101, -108, -112, -110)).trend)
        assertEquals(SignalTrend.STEADY, directOf(heard(-100, -92, -108, -101, -93, -104)).trend)
        assertNull(directOf(heard(-110, -110, -110, -90, -90)).trend, "Too few")
    }

    @Test
    fun `what was heard long before does not count for the trend`() {
        val later =
            heard(-100, -100, -100).map {
                it.copy(
                    fixTime = it.fixTime + 30.minutes,
                    rxTime =
                        it.rxTime + 30.minutes,
                )
            }
        assertNull(directOf(heard(-110, -110, -110) + later).trend)
    }

    @Test
    fun `through another node its strength is not that of the collar`() {
        val repeated = Samples.fix(6).copy(reception = Reception(10f, -50, 2))
        assertEquals(CollarSignal.Repeated(repeated.rxTime, 2), of(heard(-110) + repeated))
        // And it does not count for the trend of the others.
        val again = Samples.fix(7).copy(reception = Reception(10f, -100, 0))
        assertEquals(SignalTrend.STEADY, directOf(heard(-100, -100, -100, -100, -100) + repeated + again).trend)
    }

    @Test
    fun `without data it says nothing`() {
        assertNull(of(emptyList()))
        assertNull(of(listOf(Samples.fix(0))))
        assertNull(of(listOf(Samples.fix(0).copy(reception = Reception(hopsAway = 0)))))
        assertNull(of(heard(-90).map { it.copy(source = PositionSource.NODEDB) }))
    }
}
