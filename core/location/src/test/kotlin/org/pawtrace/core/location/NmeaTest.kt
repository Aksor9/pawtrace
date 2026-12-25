package org.pawtrace.core.location

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NmeaTest {
    @Test
    fun `it reads the sea level of any constellation`() {
        assertEquals(
            51.7,
            geoidSeparationM("\$GNGGA,101530.00,4236.0000,N,00001.2000,E,1,12,0.8,1712.4,M,51.7,M,,*5A\r\n"),
        )
        assertEquals(-34.0, geoidSeparationM("\$GPGGA,101530.00,4042.0000,N,07400.0000,W,2,09,1.1,12.0,M,-34.0,M,,*41"))
    }

    @Test
    fun `it does not make up what the chip does not say`() {
        val without =
            listOf(
                "",
                "\$GNRMC,101530.00,A,4236.0000,N,00001.2000,E,0.1,,140326,,,A*7F",
                // No fix.
                "\$GNGGA,101530.00,,,,,0,00,99.9,,,,,,*41",
                "\$GNGGA,101530.00,,,,,0,00,99.9,0.0,M,51.7,M,,*41",
                // A chip that does not know where the sea is.
                "\$GNGGA,101530.00,4236.0000,N,00001.2000,E,1,12,0.8,1764.1,M,0.0,M,,*5A",
                "\$GNGGA,101530.00,4236.0000,N,00001.2000,E,1,12,0.8,1764.1,M,,M,,*5A",
                "\$GNGGA,1015",
            )
        without.forEach { assertNull(geoidSeparationM(it), it) }
    }
}
