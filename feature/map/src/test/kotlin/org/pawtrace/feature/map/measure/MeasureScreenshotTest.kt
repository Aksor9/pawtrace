package org.pawtrace.feature.map.measure

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.map.car
import org.pawtrace.feature.map.places.Around
import org.pawtrace.feature.map.places.Placement

/** Without the map, which is native code. */
class MeasureScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val around = Around(user = Samples.PLACE, markers = listOf(car))

    private fun capture(
        name: String,
        state: MeasureUiState,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            MeasureScreen(
                state,
                MapCameraState(MapViewport(Geodesy.destination(Samples.PLACE, 45.0, 1_240.0), zoom = 14.0)),
                Placement(isStarted = true),
                {},
                {},
                Modifier.height(720.dp),
            )
        }
    }

    @Test
    fun loading() = capture("measure-loading", MeasureUiState())

    @Test
    fun withoutPoints() = capture("measure-empty", MeasureUiState(around = around))

    @Test
    fun measured() = capture("measure", MeasureUiState(from = Samples.PLACE, around = around))
}
