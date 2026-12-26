package org.pawtrace.feature.map

import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.map.MapLayer
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.tracking.Battery
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.Samples
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Everything but the map, which is native code and has its own test in an emulator. */
@OptIn(ExperimentalMaterial3Api::class)
class MapScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val animals = SubjectsState.Ready(listOf(Luna, Kira, Thor))

    private fun captureScreen(
        name: String,
        state: MapUiState,
        isExpanded: Boolean = false,
        height: Dp = 720.dp,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            val initial = if (isExpanded) SheetValue.Expanded else SheetValue.PartiallyExpanded
            val sheet = rememberBottomSheetState(initial, setOf(SheetValue.PartiallyExpanded, SheetValue.Expanded))
            MapScreen(
                state = state,
                camera = MapCameraState(),
                actions = MapActions(onEvent = {}),
                modifier = Modifier.height(height),
                heading = { Heading(10.0) },
                sheet = rememberBottomSheetScaffoldState(sheet),
            )
        }
    }

    @Test
    fun loading() = captureScreen("loading", MapUiState())

    @Test
    fun empty() = captureScreen("empty", MapUiState(SubjectsState.Ready(emptyList())))

    @Test
    fun location() = captureScreen("location", MapUiState(animals, availability = LocationAvailability.NO_PERMISSION))

    @Test
    fun error() =
        captureScreen(
            "error",
            MapUiState(
                SubjectsState.Failed(AppError.Storage("read")),
                gateway = GatewayStatus(ConnectionState.Failed(ConnectionFailure.BLUETOOTH_OFF)),
            ),
        )

    @Test
    fun collapsed() =
        captureScreen(
            "collapsed",
            MapUiState(
                animals,
                gateway = GatewayStatus(ConnectionState.Reconnecting(GatewayTarget.Simulated("walk"), attempt = 2)),
                outingDuration = 80.minutes,
            ),
        )

    private val ready = ConnectionState.Ready(GatewayTarget.Simulated("walk"), GatewayInfo(NodeNum(1), "2.7.15"))

    @Test
    fun gateway() =
        captureScreen(
            "gateway",
            MapUiState(
                animals,
                availability = LocationAvailability.TURNED_OFF,
                user = UserPlace(UserLocation(Samples.PLACE, Samples.START), UserPlaceSource.GATEWAY, 40.seconds),
                gateway = GatewayStatus(ready, Battery(78, isLow = false), channelUtilizationPct = 6f),
                outingDuration = 80.minutes,
            ),
        )

    @Test
    fun gatewayWithoutBattery() =
        captureScreen(
            "gateway-low",
            MapUiState(animals, gateway = GatewayStatus(ready, Battery(12, isLow = true), 31f)),
        )

    @Test
    fun expanded() = captureScreen("expanded", MapUiState(animals), isExpanded = true)

    @Test
    fun expandedInAnOuting() {
        val walked = SubjectsState.Ready(listOf(Luna.copy(coveredM = 3_240.0), Kira.copy(coveredM = 860.0), Thor))
        captureScreen("expanded-outing", MapUiState(walked, outingDuration = 80.minutes), isExpanded = true)
    }

    @Test
    fun searching() = captureScreen("searching", MapUiState(Searched, gateway = GatewayStatus(ready)))

    @Test
    fun searchingInTheList() = captureScreen("searching-list", MapUiState(Searched), isExpanded = true)

    @Test
    fun offlineMap() = captureScreen("offline-map", MapUiState(animals, maps = listOf(offlineMap)))

    @Test
    fun inactiveLeash() = captureScreen("inactive-leash", MapUiState(animals, isLeashInactive = true))

    @Test
    fun layers() = capture("layers") { LayersMenu(MapLayer.entries.toSet() - MapLayer.NODES, {}, {}, {}) }

    @Test
    fun selected() =
        captureScreen("selected", MapUiState(animals, choices = MapChoices(selected = Luna.id, followed = Luna.id)))

    /** The card comes before the buttons. */
    @Test
    fun selectedOnASmallScreen() =
        captureScreen(
            "selected-small",
            MapUiState(animals, choices = MapChoices(selected = Luna.id)),
            height = 440.dp,
        )
}
