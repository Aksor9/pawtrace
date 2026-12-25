package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.testing.SearchSamples
import org.pawtrace.core.designsystem.testing.SearchSamples.luna
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.search.SearchRequest
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@RunWith(AndroidJUnit4::class)
class SearchModeTest {
    @get:Rule
    val compose = createComposeRule()

    private val requests = mutableListOf<SearchRequest>()
    private var sight by mutableStateOf(SearchSamples.sight())
    private var question by mutableStateOf(SearchSamples.question)

    private fun showControl() = compose.setContent { PawTraceTheme { SearchControl(sight, requests::add) } }

    private fun showQuestion() = compose.setContent { PawTraceTheme { SearchQuestionText(question, requests::add) } }

    private fun says(vararg texts: String) =
        texts.forEach { compose.onNodeWithText(it, substring = true).assertExists() }

    @Test
    fun `one touch turns it on, and another one turns it off`() {
        showControl()
        compose.onNodeWithText("Turn on search").assertHeightIsAtLeast(56.dp).performClick()
        sight = SearchSamples.sight(SearchSamples.search(IntervalStatus.PENDING))
        compose.onNodeWithText("Turn on search").assertDoesNotExist()
        compose
            .onNodeWithContentDescription("Turn off the search for Luna")
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(listOf(SearchRequest.Start(luna.id), SearchRequest.Stop(luna.id)), requests)
    }

    @Test
    fun `it says how often, until when, and whether the collar does it`() {
        showControl()
        sight = SearchSamples.sight(SearchSamples.search(IntervalStatus.PENDING))
        says("Search mode", "Every 15 s. 28 min left.", "Waiting for the collar.")
        sight = SearchSamples.sight(SearchSamples.search(IntervalStatus.CONFIRMED), left = 20.seconds)
        says("Every 15 s. 1 min left.", "Confirmed.")
        sight = SearchSamples.sight(SearchSamples.search(IntervalStatus.PENDING).copy(failedAt = SearchSamples.now))
        says("Out of sync.", "28 min left")
    }

    @Test
    fun `after it, the collar can still be fast`() {
        showControl()
        val normal = SearchSamples.search(IntervalStatus.RESTORING).copy(profile = IntervalProfile.NORMAL)
        sight = SearchSamples.sight(normal, left = null)
        says("Going back to its normal interval")
        sight = SearchSamples.sight(normal.copy(failedAt = SearchSamples.now), left = null)
        says("Out of sync.")
        compose.onNodeWithText("Turn on search").assertHasClickAction()
    }

    @Test
    fun `it is not offered if the firmware would not allow it, or if there is no collar`() {
        showControl()
        sight = SearchSamples.sight().copy(isChannelPublic = true)
        says("Give your collars a private channel.")
        compose.onNodeWithText("Turn on search").assertDoesNotExist()
        sight = SearchSamples.sight().copy(controls = null)
        compose.onNodeWithText("Turn on search").assertDoesNotExist()
        compose.onNodeWithText("private channel", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the user knows what it costs before saying yes`() {
        showQuestion()
        says(
            "Turn on search mode?",
            "The collar will say where it is every 15 s for 30 min.",
            "Each position takes 0.72 s, so a collar will be talking 4.8% of the time.",
            "The limit in your region is 10%.",
            "the battery would last at least 23 h more. Without it, about 46 h.",
        )
        compose.onNodeWithText("Turn on search").performClick()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(listOf(SearchRequest.Accept, SearchRequest.Decline), requests)
    }

    @Test
    fun `for all, it says how much they take together`() {
        question = SearchSamples.question.copy(target = null, cost = SearchSamples.ofThreeOverTheLimit)
        showQuestion()
        says(
            "Turn on search mode for all the animals?",
            "Each collar will say",
            "The limit in your region is 10%, so the collar will stop talking every now and then.",
            "All of them together will take 87.4% of the time",
            "the first battery to run out would last at least 40 min more. Without it, about 12 h.",
        )
    }

    @Test
    fun `what is not known is said`() {
        question = SearchQuestion(luna.id, FasterCost(15.seconds), 30.minutes)
        showQuestion()
        says("Your node is not connected, so", "The app does not know yet how long the battery will last.")
    }

    @Test
    fun `the outing mode has its own words`() {
        val answers = mutableListOf<Boolean>()
        compose.setContent { PawTraceTheme { OutingModeQuestionText(SearchSamples.outingCost, answers::add) } }
        says(
            "Turn on outing mode?",
            "During an outing, the collar will say where it is every 30 s.",
            "so a collar will be talking 2.4% of the time.",
            "the battery would last at least 23 h more. Without this mode, about 46 h.",
        )
        compose.onNodeWithText("Turn on outing mode").performClick()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(listOf(true, false), answers)
    }

    @Test
    @Config(qualifiers = "es")
    fun `it speaks Spanish`() {
        showQuestion()
        says(
            "Cada posición tarda 0,72 s, así que un collar estará hablando el 4,8\u00A0% del tiempo.",
            "la batería duraría al menos 23 h más. Sin ella, 46 h aproximadamente.",
        )
    }
}
