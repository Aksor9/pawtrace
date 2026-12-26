package org.pawtrace.feature.map.places

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.place.MarkerDraft
import org.pawtrace.core.domain.place.ZoneDraft
import org.pawtrace.core.domain.place.ZoneKind
import org.pawtrace.core.domain.place.ZoneProblem
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.map.car
import org.pawtrace.feature.map.farm

/** Without the map, which is native code. */
class PlacesScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val corners =
        listOf(42.64 to -0.02, 42.65 to -0.01, 42.66 to -0.02).map { (lat, lon) -> LatLonE7.ofDegrees(lat, lon) }
    private val orchard = Geofence(GeofenceId("orchard"), "Orchard", Geofence.Shape.Polygon(corners))
    private val around = Around(user = Samples.PLACE, markers = listOf(car))

    private fun captureList(
        name: String,
        state: PlacesUiState,
        height: Int = 760,
    ) = capture(name) { PlacesScreen(state, PlacesLinks({}, {}, {}), {}, {}, Modifier.height(height.dp)) }

    private fun captureForm(
        name: String,
        kind: PlaceKind,
        state: EditPlaceUiState,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            EditPlaceScreen(
                kind,
                state,
                MapCameraState(MapViewport(Samples.PLACE, zoom = 14.0)),
                Placement(isStarted = true),
                EditPlaceActions({}),
                Modifier.height(720.dp),
            )
        }
    }

    @Test
    fun loading() = captureList("places-loading", PlacesUiState())

    @Test
    fun empty() = captureList("places-empty", PlacesUiState(zones = emptyList()))

    @Test
    fun content() =
        captureList(
            "places",
            PlacesUiState(zones = listOf(farm, orchard), markers = listOf(car), import = ZoneImport.Done(1)),
            height = 1500,
        )

    @Test
    fun error() =
        captureList(
            "places-error",
            PlacesUiState(zones = listOf(farm), import = ZoneImport.Failed(AppError.ZoneFileUnreadable)),
        )

    @Test
    fun exported() =
        captureList(
            "places-exported",
            PlacesUiState(zones = emptyList(), markers = listOf(car), export = PlacesExport.Saved),
            height = 1300,
        )

    @Test
    fun zoneLoading() = captureForm("zone-loading", PlaceKind.ZONE, EditPlaceUiState.Loading)

    @Test
    fun circle() =
        captureForm("zone-circle", PlaceKind.ZONE, EditPlaceUiState.Form(ZoneDraft(radiusM = 200), around = around))

    @Test
    fun polygon() =
        captureForm(
            "zone-polygon",
            PlaceKind.ZONE,
            EditPlaceUiState.Form(
                ZoneDraft("Orchard", ZoneKind.POLYGON, radiusM = 200, corners.take(2)),
                isNew = false,
                isUsed = true,
                problem = ZoneProblem.FEW_CORNERS,
            ),
        )

    @Test
    fun marker() =
        captureForm(
            "marker",
            PlaceKind.MARKER,
            EditPlaceUiState.Form(
                MarkerDraft(car.name, car.iconKey),
                isNew = false,
                error = AppError.Storage("write"),
                around = around,
            ),
        )
}
