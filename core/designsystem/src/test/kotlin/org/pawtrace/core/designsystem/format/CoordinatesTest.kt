package org.pawtrace.core.designsystem.format

import org.junit.Test
import org.pawtrace.core.domain.settings.CoordinateFormat
import org.pawtrace.core.model.LatLonE7
import kotlin.test.assertEquals

class CoordinatesTest {
    private val ordesa = LatLonE7(426_955_000, 8_520_000)

    @Test
    fun `each format says the same place`() {
        assertEquals("42.695500, 0.852000", ordesa.text(CoordinateFormat.DECIMAL))
        assertEquals("""42°41'43.80"N 0°51'07.20"E""", ordesa.text(CoordinateFormat.DMS))
        assertEquals("31T 324054 4729238", ordesa.text(CoordinateFormat.UTM))
    }

    @Test
    fun `where there is no UTM it says the degrees`() {
        assertEquals("89.000000, 0.000000", LatLonE7(890_000_000, 0).text(CoordinateFormat.UTM))
    }
}
