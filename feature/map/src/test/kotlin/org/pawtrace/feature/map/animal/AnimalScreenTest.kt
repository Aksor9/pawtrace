package org.pawtrace.feature.map.animal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.testing.SearchSamples
import org.pawtrace.core.designsystem.testing.SearchSamples.luna
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.search.SearchRequest
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class AnimalScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `its search starts and ends in its sheet`() {
        val events = mutableListOf<AnimalUiEvent>()
        var sight by mutableStateOf(SearchSamples.sight())
        compose.setContent {
            PawTraceTheme { AnimalScreen(AnimalUiState.Content(sight), events::add, onNavigate = {}, onBack = {}) }
        }
        compose.onNodeWithText("Turn on search").performScrollTo().performClick()
        sight = SearchSamples.sight(SearchSamples.search(IntervalStatus.PENDING))
        compose.onNodeWithText("Waiting for the collar.").assertExists()
        compose.onNodeWithContentDescription("Turn off the search for Luna").performScrollTo().performClick()
        val expected = listOf(SearchRequest.Start(luna.id), SearchRequest.Stop(luna.id))
        assertEquals<List<AnimalUiEvent>>(expected.map(AnimalUiEvent::SearchRequested), events)
    }
}
