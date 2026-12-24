package org.pawtrace.core.mapui

import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.domain.settings.Units
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class ScaleBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `it takes the longest round distance that fits`() {
        assertEquals(200.0, scaleLengthM(499.0, Units.METRIC))
        assertEquals(5000.0, scaleLengthM(5000.0, Units.METRIC))
        assertEquals(500 * 0.3048, scaleLengthM(300.0, Units.IMPERIAL), 1e-9)
        assertEquals(0.2 * 1609.344, scaleLengthM(400.0, Units.IMPERIAL), 1e-9)
        assertEquals(2 * 1609.344, scaleLengthM(5000.0, Units.IMPERIAL), 1e-9)
    }

    @Test
    fun `it is as long as its distance`() {
        // 96 dp are 288 m, so the bar is of 200 m.
        compose.setContent { ScaleBar(metersPerDp = 3.0, units = Units.METRIC) }
        compose.onNodeWithContentDescription("Scale: 200 m").assertWidthIsAtLeast(66.dp)
    }
}
