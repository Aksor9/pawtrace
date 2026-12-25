package org.pawtrace.feature.map.animal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Test
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals

class TrackSketchTest {
    private val canvas = Size(300f, 100f)

    private fun assertNear(
        expected: Offset,
        actual: Offset,
    ) = assertEquals(0f, (expected - actual).getDistance(), absoluteTolerance = 0.5f, "$actual")

    @Test
    fun `a square is still a square, with the north up and in the middle`() {
        val north = Geodesy.destination(Samples.PLACE, 0.0, 500.0)
        val corner = Geodesy.destination(north, 90.0, 500.0)
        val points = listOf(Samples.PLACE, north, corner).fitIn(canvas)
        listOf(Offset(100f, 100f), Offset(100f, 0f), Offset(200f, 0f)).forEachIndexed { index, expected ->
            assertNear(expected, points[index])
        }
    }

    @Test
    fun `who does not move is a point in the middle`() {
        val points = listOf(Samples.PLACE, Samples.PLACE).fitIn(canvas)
        assertEquals(listOf(Offset(150f, 50f), Offset(150f, 50f)), points)
    }
}
