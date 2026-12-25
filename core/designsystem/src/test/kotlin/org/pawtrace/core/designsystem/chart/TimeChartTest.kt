package org.pawtrace.core.designsystem.chart

import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimeChartTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val touched = mutableListOf<Instant>()

    private fun draw() =
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            view.draw(Canvas(createBitmap(view.width, view.height)))
        }

    private fun show(series: TimeSeries) =
        compose.setContent {
            PawTraceTheme { TimeChart(series, Color.Red, "From 1,500 to 1,600 m", onCursor = { touched += it }) }
        }

    @Test
    fun `a finger says which moment it is looking at`() {
        show(ChartSamples.climb)
        // Vico finds out where the points are while it draws them.
        draw()
        compose.onNodeWithContentDescription("From 1,500 to 1,600 m").performTouchInput {
            down(Offset(width - 1f, centerY))
            moveTo(Offset(width / 2f, centerY))
            moveTo(Offset(width / 3f, centerY))
            up()
        }
        val times =
            ChartSamples.climb.lines
                .flatten()
                .map { it.time }
        assertEquals(times.last(), touched.first())
        assertTrue(touched.size >= 3 && times.containsAll(touched), "$touched")
        assertEquals(touched.sortedDescending(), touched)
    }

    @Test
    fun `without data there is no chart`() {
        val start = ChartSamples.START
        show(TimeSeries(emptyList(), ChartSamples.climb.scale, start..start + 1.minutes))
        compose.onAllNodesWithContentDescription("From 1,500 to 1,600 m").assertCountEquals(0)
    }
}
