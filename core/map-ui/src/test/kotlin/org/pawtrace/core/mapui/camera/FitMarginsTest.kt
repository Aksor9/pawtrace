package org.pawtrace.core.mapui.camera

import androidx.compose.ui.unit.Density
import org.junit.Test
import kotlin.test.assertContentEquals

class FitMarginsTest {
    private val margins = FitMargins(Density(2f))
    private val bounds = GeoBounds(42.0, 0.0, 43.0, 1.0)
    private val markers = CameraMove.Fit(bounds, maxZoom = 14.0, hasMarkers = true)
    private val area = CameraMove.Fit(bounds, maxZoom = 14.0, hasMarkers = false)
    private val nothing = DoubleArray(4)

    @Test
    fun `the markers have room for their texts, over what covers the map`() {
        val padding = doubleArrayOf(0.0, 100.0, 0.0, 200.0)
        val expected = intArrayOf(96, 196, 96, 344)
        assertContentEquals(expected, margins.around(markers, padding, width = 1_000f, height = 2_000f))
    }

    @Test
    fun `the centre of an area is that of the map`() =
        assertContentEquals(intArrayOf(48, 48, 48, 48), margins.around(area, nothing, width = 1_000f, height = 2_000f))

    @Test
    fun `half of a small map is always left`() {
        assertContentEquals(intArrayOf(96, 50, 96, 50), margins.around(markers, nothing, width = 720f, height = 200f))
        assertContentEquals(intArrayOf(25, 48, 25, 48), margins.around(area, nothing, width = 100f, height = 1_000f))
    }
}
