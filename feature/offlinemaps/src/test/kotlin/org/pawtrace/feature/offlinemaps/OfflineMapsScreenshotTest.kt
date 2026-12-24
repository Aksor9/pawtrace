package org.pawtrace.feature.offlinemaps

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.MapImport
import org.pawtrace.core.domain.map.MapPart
import org.pawtrace.core.domain.map.MapPlan
import org.pawtrace.core.domain.map.MapSourceDraft
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.mapui.camera.MapViewport
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.feature.offlinemaps.download.AreaPickerState
import org.pawtrace.feature.offlinemaps.download.AreaScreen
import org.pawtrace.feature.offlinemaps.download.AreaShape
import org.pawtrace.feature.offlinemaps.download.DetailsActions
import org.pawtrace.feature.offlinemaps.download.DetailsScreen
import org.pawtrace.feature.offlinemaps.download.DownloadDetails
import org.pawtrace.feature.offlinemaps.download.DownloadMapUiState
import org.pawtrace.feature.offlinemaps.download.Estimate
import org.pawtrace.feature.offlinemaps.download.Overview
import org.pawtrace.feature.offlinemaps.download.SourceChoice
import org.pawtrace.feature.offlinemaps.list.MapStorage
import org.pawtrace.feature.offlinemaps.list.OfflineMapsActions
import org.pawtrace.feature.offlinemaps.list.OfflineMapsScreen
import org.pawtrace.feature.offlinemaps.list.OfflineMapsUiState
import org.pawtrace.feature.offlinemaps.list.ShownMap
import org.pawtrace.feature.offlinemaps.source.AddSourceScreen
import org.pawtrace.feature.offlinemaps.source.AddSourceUiState

class OfflineMapsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val storage = MapStorage(used = 1_350_000_000, quota = 4_294_967_296, freeInPhone = 23_000_000_000)
    private val plan =
        MapPlan(
            Maps.ordesa.bounds,
            listOf(MapPart(Maps.base, 14)),
            bytes = 48_000_000,
            isExact = true,
            problem = null,
            bestZoom = 14,
        )
    private val details =
        DownloadDetails(
            area = Maps.ordesa.bounds,
            name = "Ordesa",
            sources =
                listOf(
                    SourceChoice(Maps.base, isChosen = true),
                    SourceChoice(Maps.relief, isChosen = false),
                    SourceChoice(
                        Maps.paid.copy(id = MapSourceId("own")),
                        isChosen = false,
                        needsKey = true,
                        isOwn = true,
                    ),
                ),
            maxZoom = 14,
            zooms = 3..15,
            estimate = Estimate.Ready(plan),
        )

    private fun captureList(
        name: String,
        state: OfflineMapsUiState,
        height: Int = 760,
    ) = capture(name) { OfflineMapsScreen(state, OfflineMapsActions({}), Modifier.height(height.dp)) }

    private fun captureDetails(
        name: String,
        details: DownloadDetails,
    ) = capture(name) { DetailsScreen(details, error = null, DetailsActions({}), Modifier.height(1000.dp)) }

    private fun captureArea(
        name: String,
        state: DownloadMapUiState,
        shape: AreaShape,
    ) = capture(name) {
        // The map needs a real phone, so here it is only a background.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            val camera = MapCameraState(MapViewport(LatLonE7.ofDegrees(42.65, 0.03), zoom = 9.5))
            AreaScreen(state, camera, AreaPickerState(shape), {}, {}, Modifier.height(720.dp))
        }
    }

    @Test
    fun loading() = captureList("loading", OfflineMapsUiState(), height = 400)

    @Test
    fun empty() = captureList("empty", OfflineMapsUiState(emptyList(), storage))

    @Test
    fun content() {
        val downloading =
            Maps.ordesa.copy(
                RegionId("2"),
                name = "Posets",
                status = RegionStatus.DOWNLOADING,
                filePath = null,
                sizeBytes = 0,
            )
        val old = Maps.ordesa.copy(RegionId("3"), look = Maps.relief.look, status = RegionStatus.OUTDATED, maxZoom = 12)
        val maps = listOf(ShownMap(downloading, 0.45f), ShownMap(Maps.ordesa), ShownMap(old), ShownMap(Maps.imported))
        captureList("content", OfflineMapsUiState(maps, storage), height = 1150)
    }

    @Test
    fun error() {
        val full =
            Maps.ordesa.copy(
                status = RegionStatus.FATAL_ERROR,
                errorCode = AppError.MapNoSpace.code,
                filePath = null,
            )
        val failed = MapImport.Failed(AppError.MapFileUnsupported)
        captureList("error", OfflineMapsUiState(listOf(ShownMap(full)), storage, failed), height = 900)
    }

    @Test
    fun importing() {
        val import = MapImport.Running(DownloadProgress(3, 10))
        captureList("importing", OfflineMapsUiState(emptyList(), storage, import), height = 900)
    }

    @Test
    fun areaOverview() {
        val offer = Overview.Offered(Estimate.Ready(plan))
        captureArea("area-overview", DownloadMapUiState(emptyList(), overview = offer), AreaShape.RECTANGLE)
    }

    @Test
    fun area() {
        val relief = Maps.ordesa.copy(RegionId("2"), look = Maps.relief.look)
        val here = LatLonE7.ofDegrees(42.65, 0.03)
        val state = DownloadMapUiState(listOf(Maps.ordesa, relief), here, overview = Overview.Downloading(0.3f))
        captureArea("area", state, AreaShape.RECTANGLE)
    }

    @Test
    fun areaCircle() {
        val state = DownloadMapUiState(listOf(Maps.ordesa), user = LatLonE7.ofDegrees(42.65, 0.03))
        captureArea("area-circle", state, AreaShape.CIRCLE)
    }

    @Test
    fun details() = captureDetails("details", details)

    @Test
    fun detailsOverLimit() {
        val tooBig = plan.copy(bytes = null, problem = AppError.MapAreaTooBig, bestZoom = 12)
        captureDetails("details-over-limit", details.copy(estimate = Estimate.Ready(tooBig)))
    }

    @Test
    fun source() {
        val draft = MapSourceDraft("My agency", "http://tiles.example.org/{z}/{x}/{y}.png", maxZoom = 15)
        capture("source") { AddSourceScreen(AddSourceUiState(draft, draft.problems), {}, {}, Modifier.height(1300.dp)) }
    }
}
