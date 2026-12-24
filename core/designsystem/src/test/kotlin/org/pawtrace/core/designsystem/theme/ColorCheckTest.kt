package org.pawtrace.core.designsystem.theme

import org.junit.Test
import org.pawtrace.core.model.ColorArgb
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RF-ANI-06. */
class ColorCheckTest {
    private val light = ColorArgb(0xFFF5_F7F4)
    private val dark = ColorArgb(0xFF0E_1512)
    private val check = ColorCheck(listOf(light, dark))

    @Test
    fun `a colour has to stand out over every background`() {
        val pale = ColorArgb(0xFFFF_E082)
        val deep = ColorArgb(0xFF1A_237E)
        assertFalse(check.isVisible(pale))
        assertFalse(check.isVisible(deep))
        assertTrue(ColorCheck(listOf(dark)).isVisible(pale))
        assertTrue(ColorCheck(listOf(light)).isVisible(deep))
        assertTrue(check.isVisible(ColorArgb(0xFFC8_553D)))
    }

    /** Grey 0x949494 has 3.03:1 over white, and 0x959595 has 2.99:1. */
    @Test
    fun `the limit is that of WCAG`() {
        val white = ColorCheck(listOf(ColorArgb(0xFFFF_FFFF)))
        assertTrue(white.isVisible(ColorArgb(0xFF94_9494)))
        assertFalse(white.isVisible(ColorArgb(0xFF95_9595)))
    }

    @Test
    fun `there is a visible colour close to any other`() {
        val channels = listOf(0L, 0x40L, 0x80L, 0xC0L, 0xFFL)
        for (red in channels) {
            for (green in channels) {
                for (blue in channels) {
                    val color = ColorArgb(0xFF00_0000 or (red shl 16) or (green shl 8) or blue)
                    val similar = assertNotNull(check.similarTo(color), "$color")
                    assertTrue(check.isVisible(similar), "$similar, for $color")
                    if (check.isVisible(color)) assertEquals(color, similar)
                }
            }
        }
    }

    @Test
    fun `a pale colour gets darker and a deep one gets lighter, and both keep their tone`() {
        val yellow = assertNotNull(check.similarTo(ColorArgb(0xFFFF_FF00))).value
        assertEquals(yellow shr 16 and 0xFF, yellow shr 8 and 0xFF)
        assertEquals(0, yellow and 0xFF)
        val blue = assertNotNull(check.similarTo(ColorArgb(0xFF00_0080))).value
        assertEquals(blue shr 16 and 0xFF, blue shr 8 and 0xFF)
        assertTrue(blue and 0xFF > 0x80)
    }

    @Test
    fun `it says so when no colour can be seen on all the backgrounds`() {
        val greys = listOf(0xFF00_0000, 0xFF55_5555, 0xFF99_9999, 0xFFFF_FFFF).map(::ColorArgb)
        assertNull(ColorCheck(greys).similarTo(light))
    }
}
