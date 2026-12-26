package org.pawtrace.feature.map

import androidx.compose.foundation.layout.height
import androidx.compose.material3.BottomSheetScaffoldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.map.MapLayer
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.domain.tracking.TrackerStatus
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.model.SubjectId
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class MapScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<MapUiEvent>()
    private var outings = 0
    private var newOutings = 0
    private var openedLayers = 0
    private var openedLists = 0
    private val opened = mutableListOf<SubjectId>()

    private lateinit var sheet: BottomSheetScaffoldState

    private fun show(state: MapUiState) = show { state }

    private fun show(
        height: Dp = 720.dp,
        state: () -> MapUiState,
    ) = compose.setContent {
        sheet = rememberBottomSheetScaffoldState()
        PawTraceTheme(ThemeMode.LIGHT) {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MapScreen(
                    state(),
                    MapCameraState(),
                    MapActions(
                        events::add,
                        onOpenAnimal = opened::add,
                        onOutingClick = { outings++ },
                        onNewOuting = { newOutings++ },
                        onLayers = { openedLayers++ },
                        onOpenList = { openedLists++ },
                    ),
                    Modifier.height(height),
                    sheet = sheet,
                )
            }
        }
    }

    @Test
    fun `the collapsed list shows the animal in the worst state`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna, Kira))))
        compose.onAllNodesWithText("Kira").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Luna").assertIsNotDisplayed()
    }

    @Test
    fun `the list does not open by itself when the animals arrive`() {
        var state by mutableStateOf(MapUiState())
        show { state }
        compose.waitForIdle()
        state = MapUiState(SubjectsState.Failed(AppError.Storage("read")))
        compose.waitForIdle()
        state = MapUiState()
        compose.waitForIdle()
        state = MapUiState(SubjectsState.Ready(listOf(Luna)))
        compose.waitForIdle()
        assertEquals(SheetValue.PartiallyExpanded, sheet.bottomSheetState.targetValue)
        state = MapUiState(SubjectsState.Ready(listOf(Luna, Kira, Thor)))
        compose.waitForIdle()
        assertEquals(SheetValue.PartiallyExpanded, sheet.bottomSheetState.targetValue)
    }

    @Test
    fun `touching a row asks to centre its animal`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna, Kira))))
        compose.onAllNodesWithText("Kira").onFirst().performClick()
        assertEquals<List<MapUiEvent>>(listOf(MapUiEvent.SubjectClicked(Kira.id)), events)
    }

    @Test
    fun `every control works with one touch and has a name`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna)), choices = MapChoices(selected = Luna.id)))
        compose.onNodeWithContentDescription("Centre on me").performClick()
        compose.onNodeWithContentDescription("See all the animals").performClick()
        compose.onNodeWithText("Follow").performClick()
        compose.onNodeWithText("Details").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        val expected =
            listOf(
                MapUiEvent.CenterOnMeClicked,
                MapUiEvent.FitAllClicked,
                MapUiEvent.FollowToggled(Luna.id),
                MapUiEvent.CardClosed,
            )
        assertEquals<List<MapUiEvent>>(expected, events)
        assertEquals(listOf(Luna.id), opened)
    }

    @Test
    fun `everyone can be looked for at once, if there is a collar`() {
        var state by mutableStateOf(MapUiState(SubjectsState.Ready(listOf(Luna))))
        show { state }
        compose.onNodeWithContentDescription("More options").assertDoesNotExist()
        val worn = Luna.copy(status = Luna.status.copy(tracker = TrackerStatus()))
        state = MapUiState(SubjectsState.Ready(listOf(worn)))
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Stop searching for all").assertDoesNotExist()
        compose.onNodeWithText("Search for all").performClick()
        assertEquals<List<MapUiEvent>>(listOf(MapUiEvent.SearchRequested(SearchRequest.Start())), events)
    }

    @Test
    fun `a search is in sight, and it ends where it is seen`() {
        show(MapUiState(Searched))
        compose.onNodeWithText("Searching, 28 min").performClick()
        compose.onAllNodesWithText("Waiting for the collar.").onFirst().assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Turn off the search for Kira").onFirst().performClick()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Search for all").assertDoesNotExist()
        compose.onNodeWithText("Stop searching for all").performClick()
        val expected =
            listOf(
                MapUiEvent.SearchRequested(SearchRequest.Stop(Kira.id)),
                MapUiEvent.SearchRequested(SearchRequest.Stop()),
            )
        assertEquals<List<MapUiEvent>>(expected, events)
        assertEquals(1, openedLists)
    }

    @Test
    fun `the layers have their own button`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna))))
        compose.onNodeWithContentDescription("Choose what the map shows").performClick()
        assertEquals(1, openedLayers)
    }

    @Test
    fun `without room for all, the most used buttons stay`() {
        show(height = 420.dp) { MapUiState(SubjectsState.Ready(listOf(Luna))) }
        compose.onNodeWithContentDescription("Centre on me").assertIsDisplayed()
        compose.onNodeWithContentDescription("See all the animals").assertIsDisplayed()
        compose.onNodeWithContentDescription("Choose what the map shows").assertIsNotDisplayed()
    }

    @Test
    fun `each layer has its switch, and the places their link`() {
        val links = mutableListOf<String>()
        compose.setContent {
            PawTraceTheme {
                LayersMenu(setOf(MapLayer.BASE), events::add, { links += "places" }, { links += "measure" })
            }
        }
        compose.onNodeWithText("Offline maps").performClick()
        compose.onNodeWithText("Zones").performClick()
        val expected =
            listOf(MapUiEvent.LayerToggled(MapLayer.BASE, false), MapUiEvent.LayerToggled(MapLayer.ZONES, true))
        assertEquals<List<MapUiEvent>>(expected, events)
        compose.onNodeWithText("Zones and markers").performScrollTo().performClick()
        compose.onNodeWithText("Measure a distance").performScrollTo().performClick()
        assertEquals(listOf("places", "measure"), links)
    }

    @Test
    fun `a leash that does not watch says so, and touching it looks for the user`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna)), isLeashInactive = true))
        compose.onNodeWithText("Virtual leash inactive", substring = true).performClick()
        assertEquals<List<MapUiEvent>>(listOf(MapUiEvent.CenterOnMeClicked), events)
    }

    @Test
    fun `the time of the outing leads to it`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna)), outingDuration = 80.minutes))
        compose.onNodeWithText("Outing: 1 h 20 min").performClick()
        assertEquals(1, outings)
        compose.onNodeWithText("New outing").assertDoesNotExist()
    }

    @Test
    fun `the list says how far each animal has gone, at least`() {
        show(MapUiState(SubjectsState.Ready(listOf(Luna.copy(coveredM = 3_240.0)))))
        // Also as the worst one, which is always in sight.
        compose.onAllNodesWithText("At least 3.2 km in this outing", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `with animals, an outing can start from the map`() {
        var state by mutableStateOf(MapUiState(SubjectsState.Ready(emptyList())))
        show { state }
        compose.onNodeWithText("New outing").assertDoesNotExist()
        state = MapUiState(SubjectsState.Ready(listOf(Luna)))
        compose.onNodeWithText("New outing").performClick()
        assertEquals(1, newOutings)
    }

    @Test
    fun `a position without error data says so`() {
        show(MapUiState(SubjectsState.Ready(listOf(Kira)), choices = MapChoices(selected = Kira.id)))
        compose.onNodeWithText("Unknown accuracy", substring = true).assertIsDisplayed()
    }

    @Test
    fun `it explains why it wants the location`() {
        show(MapUiState(SubjectsState.Ready(listOf(Thor)), availability = LocationAvailability.NO_PERMISSION))
        compose.onNodeWithText("Not now").performClick()
        assertEquals<List<MapUiEvent>>(listOf(MapUiEvent.LocationDeclined), events)
    }
}
