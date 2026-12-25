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
class SpeedsTest {
    private val spanish = Locale.forLanguageTag("es-ES")

    @Test
    fun `a slow speed has tenths`() {
        fun speed(
            kmh: Double,
            units: Units = Units.METRIC,
        ) = preciseSpeedQuantity(kmh, units, spanish)
        assertEquals(Quantity("2,8", R.string.unit_kmh), speed(2.84))
        assertEquals(Quantity("10", R.string.unit_kmh), speed(9.96))
        assertEquals(Quantity("22", R.string.unit_kmh), speed(21.6))
        assertEquals(Quantity("3,1", R.string.unit_mph), speed(5.0, Units.IMPERIAL))
        assertFailsWith<IllegalArgumentException> { speed(-1.0) }
    }
}
