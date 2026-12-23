package org.pawtrace.feature.map

import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.mapui.camera.MapCameraState
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class MapScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<MapUiEvent>()

    private fun show(state: MapUiState) =
        compose.setContent {
            PawTraceTheme(ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    MapScreen(state, MapCameraState(), MapActions(events::add), Modifier.height(720.dp))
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
        compose.onNodeWithText("Close").performClick()
        val expected =
            listOf(
                MapUiEvent.CenterOnMeClicked,
                MapUiEvent.FitAllClicked,
                MapUiEvent.FollowToggled(Luna.id),
                MapUiEvent.CardClosed,
            )
        assertEquals<List<MapUiEvent>>(expected, events)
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
