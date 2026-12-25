package org.pawtrace.core.designsystem.format

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(AndroidJUnit4::class)
class DistancesTest {
    private val spanish = Locale.forLanguageTag("es-ES")

    private fun metric(meters: Double) = distanceQuantity(meters, Units.METRIC, Locale.UK)

    @Test
    fun `metres up to a kilometre and then tenths of a kilometre`() {
        assertEquals(Quantity("0", R.string.unit_meters), metric(0.0))
        assertEquals(Quantity("999", R.string.unit_meters), metric(999.4))
        assertEquals(Quantity("1", R.string.unit_kilometers), metric(999.6))
        assertEquals(Quantity("1.3", R.string.unit_kilometers), metric(1250.0))
        assertEquals(Quantity("14.8", R.string.unit_kilometers), metric(14_812.0))
        assertEquals(Quantity("100", R.string.unit_kilometers), metric(99_960.0))
        assertEquals(Quantity("1,235", R.string.unit_kilometers), metric(1_234_567.0))
    }

    @Test
    fun `feet and miles`() {
        assertEquals(Quantity("328", R.string.unit_feet), distanceQuantity(100.0, Units.IMPERIAL, Locale.UK))
        assertEquals(Quantity("0.6", R.string.unit_miles), distanceQuantity(1000.0, Units.IMPERIAL, Locale.UK))
    }

    @Test
    fun `numbers follow the language`() =
        assertEquals(Quantity("1,2", R.string.unit_kilometers), distanceQuantity(1200.0, Units.METRIC, spanish))

    @Test
    fun `an altitude is always in metres or feet, also under the sea`() {
        assertEquals(Quantity("1.790", R.string.unit_meters), altitudeQuantity(1_790.4, Units.METRIC, spanish))
        assertEquals(Quantity("-4", R.string.unit_meters), altitudeQuantity(-4.2, Units.METRIC, spanish))
        assertEquals(Quantity("3,281", R.string.unit_feet), altitudeQuantity(1_000.0, Units.IMPERIAL, Locale.UK))
    }

    @Test
    fun `a distance is never negative`() {
        assertFailsWith<IllegalArgumentException> { metric(-1.0) }
    }
}
