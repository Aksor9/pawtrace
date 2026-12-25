package org.pawtrace.feature.navigate

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.model.Heading
import kotlin.test.assertEquals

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

    @Test
    fun `without a reliable compass since the start there is no arrow`() {
        show(NavigateUiState.Content(Heard))
        turnTo(Heading(130.0, needsCalibration = true))
        compose.onNodeWithText("There is no arrow yet", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("o'clock", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the user can say that the animal is there`() {
        show(NavigateUiState.Content(Heard))
        compose.onNodeWithText("Mark as found").performScrollTo().performClick()
        assertEquals(listOf<NavigateUiEvent>(NavigateUiEvent.Found), events)
    }
}
