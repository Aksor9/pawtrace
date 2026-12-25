package org.pawtrace.core.designsystem.chart

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BarChartTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a finger chooses a bar, also one without anything`() {
        val chosen = mutableListOf<Int>()
        val bars = listOf(3.0, 0.0, 8.0, 5.0).map { Bar(it) }
        val scale = ValueScale.of(bars.map { it.value }, minSpan = 1.0, fromZero = true)
        compose.setContent {
            PawTraceTheme { BarChart(bars, scale, chosen = 3, Color.Red, "Up to 8 km") { chosen += it } }
        }
        // Vico finds out where the bars are while it draws them.
        compose.drawOnce()
        val chart = compose.onNodeWithContentDescription("Up to 8 km")
        chart.performTouchInput { click(Offset(width - 5f, centerY)) }
        assertEquals(setOf(3), chosen.toSet())
        chosen.clear()
        // The axis of the values takes some room at the start.
        chart.performTouchInput { click(Offset(width * 0.45f, centerY)) }
        assertEquals(setOf(1), chosen.toSet())
    }

    @Test
    fun `the texts that do not fit under the bars are left out`() {
        val months = listOf(0.0, 1.0, 2.0, 3.0, 4.0)
        assertEquals(months, spaced(months, distance = 0.8))
        assertEquals(listOf(0.0, 2.0, 4.0), spaced(months, distance = 1.4))
        assertEquals(listOf(2.0, 6.0), spaced(listOf(2.0, 6.0, 9.0), distance = 4.0))
        assertEquals(emptyList(), spaced(emptyList(), distance = 1.0))
    }
}
