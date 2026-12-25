package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** What a screen reader says and what a finger can hit. How they look is in the screenshots. */
@RunWith(AndroidJUnit4::class)
class ComponentTest {
    @get:Rule
    val compose = createComposeRule()

    private val icon = ColorPainter(Color.Black)

    @Test
    fun `a row says everything that it shows, at once`() {
        val luna =
            SubjectRowState(
                name = "Luna",
                color = Color.Red,
                freshness = Freshness.DELAYED,
                age = 4.minutes,
                distance = "320 m",
                bearingDeg = 90f,
                batteryPct = 9,
                isBatteryLow = true,
                isTrackerSuspect = true,
            )
        var clicks = 0
        compose.setContent { PawTraceTheme { SubjectRow(luna, onClick = { clicks++ }) } }
        val parts: List<SemanticsMatcher> =
            listOf(
                "Luna",
                "Delayed",
                "4 min ago",
                "320 m",
                "Its collar has changed its key. Check it.",
            ).map { hasText(it) } +
                listOf("At 3 o'clock", "Low battery, 9%").map { hasContentDescription(it) }
        compose
            .onNode(parts.reduce(SemanticsMatcher::and))
            .assertHasClickAction()
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `it says when a collar is faster than normal, and if it has confirmed it`() {
        fun state(
            profile: IntervalProfile,
            status: IntervalStatus,
        ) = IntervalState(NodeNum(1), profile, TrackerIntervals(15, 5), requestedAt = Instant.DISTANT_PAST, status)
        val expected =
            mapOf(
                state(IntervalProfile.SEARCH, IntervalStatus.PENDING) to "Search mode: waiting for the collar",
                state(IntervalProfile.SEARCH, IntervalStatus.CONFIRMED) to "Search mode",
                state(IntervalProfile.OUTING, IntervalStatus.PENDING) to "Outing mode: waiting for the collar",
                state(IntervalProfile.OUTING, IntervalStatus.CONFIRMED) to "Outing mode",
                state(IntervalProfile.OUTING, IntervalStatus.RESTORING) to "Going back to outing mode",
                state(IntervalProfile.NORMAL, IntervalStatus.RESTORING) to "Going back to its normal interval",
                state(IntervalProfile.NORMAL, IntervalStatus.DESYNCED).copy(failedAt = Instant.DISTANT_PAST) to
                    "Out of sync. Its collar can be using more battery than normal.",
            )
        var shown by mutableStateOf<IntervalState?>(null)
        compose.setContent { PawTraceTheme { IntervalMode(shown) } }
        expected.forEach { (state, text) ->
            shown = state
            compose.onNodeWithText(text).assertExists()
        }
        listOf(null, state(IntervalProfile.NORMAL, IntervalStatus.CONFIRMED)).forEach {
            shown = it
            compose.onNode(hasText("mode", substring = true)).assertDoesNotExist()
        }
    }

    @Test
    fun `the main action is large`() {
        compose.setContent { PawTraceTheme { ActionButtonLarge("Navigate", onClick = {}) } }
        compose.onNodeWithText("Navigate").assertHasClickAction().assertHeightIsAtLeast(56.dp)
    }

    @Test
    fun `a chip is a button only if there is something to see`() {
        compose.setContent {
            PawTraceTheme {
                StatusChip("Reconnecting", icon, StatusTone.WARNING, onClick = {})
                StatusChip("Connected", icon, StatusTone.GOOD)
            }
        }
        compose.onNodeWithText("Reconnecting").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Connected").assertHasNoClickAction()
    }

    @Test
    fun `an error shows its code and offers its action`() {
        var clicks = 0
        compose.setContent { PawTraceTheme { ErrorState(AppError.NotConnected, onAction = { clicks++ }) } }
        compose.onNodeWithText("There is no connection with your node.").assertExists()
        compose.onNodeWithText("Code CON-001").assertExists()
        compose.onNodeWithText("Connect").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `a skeleton says that it is loading`() {
        compose.setContent { PawTraceTheme { SkeletonList() } }
        compose.onNodeWithContentDescription("Loading").assertExists()
    }
}
