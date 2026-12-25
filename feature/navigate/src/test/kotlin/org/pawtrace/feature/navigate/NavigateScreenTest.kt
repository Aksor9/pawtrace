package org.pawtrace.feature.navigate

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.device.Compass
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.compass
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.model.Heading
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class NavigateScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val headings = Channel<Heading>(Channel.UNLIMITED)
    private val sensor =
        object : HeadingSource {
            override val headings = this@NavigateScreenTest.headings.receiveAsFlow()
        }
    private val events = mutableListOf<NavigateUiEvent>()

    private fun show(state: NavigateUiState) =
        compose.setContent {
            val compass by remember { sensor.compass }.collectAsState(Compass.Starting)
            PawTraceTheme(ThemeMode.LIGHT) { NavigateScreen(state, events::add, {}) { compass } }
        }

    private fun turnTo(heading: Heading) {
        headings.trySend(heading)
        compose.waitForIdle()
    }

    /** Luna is at 40 degrees. */
    @Test
    fun `the arrow stops while the compass is not reliable`() {
        show(NavigateUiState.Content(Heard))
        turnTo(Heading(310.0))
        compose.onNodeWithContentDescription("At 3 o'clock").assertIsDisplayed()

        turnTo(Heading(130.0, needsCalibration = true))
        compose.onNodeWithContentDescription("At 3 o'clock").assertIsDisplayed()
        compose.onNodeWithText("The arrow has stopped", substring = true).assertIsDisplayed()

        turnTo(Heading(130.0))
        compose.onNodeWithContentDescription("At 9 o'clock").assertIsDisplayed()
        compose.onNodeWithText("The arrow has stopped", substring = true).assertDoesNotExist()
    }

    /** 200 dp are for the bars of Android, the tabs of the app and the notice of the demo. */
    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `in a small phone the distance is in sight without moving anything`() {
        show(NavigateUiState.Content(Heard))
        turnTo(Heading(310.0))
        val distance = compose.onNode(hasText("Distance")).getUnclippedBoundsInRoot()
        assertTrue(distance.bottom <= 640.dp - 200.dp, "It ends at ${distance.bottom}")
    }

    @Test
    fun `without a reliable compass since the start there is no arrow`() {
        show(NavigateUiState.Content(Heard))
        turnTo(Heading(130.0, needsCalibration = true))
        compose.onNodeWithText("There is no arrow yet", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("o'clock", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the search starts and ends next to the arrow`() {
        var state by mutableStateOf(NavigateUiState.Content(Heard))
        compose.setContent { PawTraceTheme(ThemeMode.LIGHT) { NavigateScreen(state, events::add, {}) } }
        compose.onNodeWithText("Turn on search").performScrollTo().performClick()
        state = NavigateUiState.Content(Searched)
        compose.onNodeWithText("Confirmed.").assertExists()
        compose.onNodeWithContentDescription("Turn off the search for Luna").performScrollTo().performClick()
        val id = Heard.status.subject.id
        val expected = listOf(SearchRequest.Start(id), SearchRequest.Stop(id))
        assertEquals<List<NavigateUiEvent>>(expected.map(NavigateUiEvent::SearchRequested), events)
    }

    @Test
    fun `the user can say that the animal is there`() {
        show(NavigateUiState.Content(Heard))
        compose.onNodeWithText("Mark as found").performScrollTo().performClick()
        assertEquals(listOf<NavigateUiEvent>(NavigateUiEvent.Found), events)
    }
}
