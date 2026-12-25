package org.pawtrace.feature.offlinemaps

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.geo.heightM
import org.pawtrace.core.geo.widthM
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.offlinemaps.download.AreaPickerState
import org.pawtrace.feature.offlinemaps.download.AreaShape
import org.pawtrace.feature.offlinemaps.download.Corner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AreaPickerTest {
    private val viewport = MapViewport(LatLonE7.ofDegrees(42.65, 0.03), zoom = 11.0)
    private val size = DpSize(360.dp, 500.dp)

    private fun AreaPickerState.area() = assertNotNull(areaIn(viewport, size, RADIUS_M))

    @Test
    fun `the whole screen`() {
        val area = AreaPickerState(AreaShape.SCREEN).area()
        assertEquals(360 * viewport.metersPerDp, area.widthM, 100.0)
        assertEquals(500 * viewport.metersPerDp, area.heightM, 100.0)
    }

    @Test
    fun `a radius around the centre`() {
        val area = AreaPickerState(AreaShape.CIRCLE).area()
        assertEquals(2 * RADIUS_M, area.widthM, 0.02 * RADIUS_M)
        assertEquals(2 * RADIUS_M, area.heightM, 0.02 * RADIUS_M)
    }

    @Test
    fun `dragging a corner moves only its two sides`() {
        val picker = AreaPickerState()
        val before = picker.area()
        picker.drag(Corner.TOP_LEFT, Offset(0.1f, 0.1f))
        val after = picker.area()
        assertEquals(before.southWest.latE7 to before.northEast.lonE7, after.southWest.latE7 to after.northEast.lonE7)
        assertTrue(after.west > before.west && after.northEast.latE7 < before.northEast.latE7)
    }

    @Test
    fun `a rectangle never turns inside out nor leaves the map`() {
        val picker = AreaPickerState()
        picker.drag(Corner.BOTTOM_RIGHT, Offset(-5f, -5f))
        assertTrue(picker.frame.width > 0.1f && picker.frame.height > 0.1f)
        repeat(100) { picker.grow(0.05f) }
        assertEquals(AreaPickerState(AreaShape.SCREEN).area(), picker.area())
    }

    @Test
    fun `there is no area before the map has a size`() =
        AreaShape.entries.forEach { assertNull(AreaPickerState(it).areaIn(viewport, DpSize.Zero, RADIUS_M)) }

    private companion object {
        const val RADIUS_M = 5_000.0
    }
}
