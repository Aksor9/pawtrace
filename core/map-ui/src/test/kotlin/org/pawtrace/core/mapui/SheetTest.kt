package org.pawtrace.core.mapui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Test
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.camera.GeoBounds
import org.pawtrace.core.model.LatLonE7
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SheetTest {
    private val valley = LatLonE7(426_000_000, 5_000_000)
    private val size = Size(400f, 300f)

    private fun place(vararg points: LatLonE7): List<Offset> {
        val all = points.toList()
        return Sheet(assertNotNull(GeoBounds.of(all))).place(all, size, margin = 20f)
    }

    private fun assertNear(
        expected: Offset,
        actual: Offset,
    ) = assertEquals(0f, (expected - actual).getDistance(), absoluteTolerance = 0.5f, "$expected and $actual")

    @Test
    fun `the north is up, and a square is a square`() {
        val east = Geodesy.destination(valley, 90.0, 1_000.0)
        val north = Geodesy.destination(valley, 0.0, 1_000.0)
        val (from, right, up) = place(valley, east, north)
        // The height is what limits it: 300 without the margins.
        assertNear(Offset(70f, 280f), from)
        assertNear(Offset(330f, 280f), right)
        assertNear(Offset(70f, 20f), up)
    }

    @Test
    fun `a straight way and a single place are in the middle`() {
        val (from, to) = place(valley, Geodesy.destination(valley, 180.0, 500.0))
        assertNear(Offset(200f, 20f), from)
        assertNear(Offset(200f, 280f), to)
        assertNear(Offset(200f, 150f), place(valley).single())
    }

    @Test
    fun `it does not turn around where the longitudes start again`() {
        val (west, east) = place(LatLonE7(0, 1_799_900_000), LatLonE7(0, -1_799_900_000))
        assertNear(Offset(20f, 150f), west)
        assertNear(Offset(380f, 150f), east)
    }
}
