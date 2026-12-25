package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.model.NodeNum
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class CollarActionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = Instant.parse("2026-01-15T14:32:00Z")
    private val collar = NodeNum(7)
    private val sent =
        CommandRecord(
            CommandRecordId("1"),
            collar,
            CommandType.REQUEST_POSITION,
            CommandPriority.USER,
            queuedAt = now,
        ).moveTo(CommandStatus.SENT, now)

    private var controls by mutableStateOf(CollarControls(collar))
    private val clicks = mutableListOf<String>()
    private val felt = mutableListOf<HapticFeedbackType>()

    private val haptics =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                felt += hapticFeedbackType
            }
        }

    private fun show() =
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                PawTraceTheme { CollarActions(controls, now, { clicks += "position" }, { clicks += "ring" }) }
            }
        }

    private fun news(record: CommandRecord) {
        controls = controls.copy(position = CommandReport(record))
        compose.waitForIdle()
    }

    @Test
    fun `only a collar that sounds can ring`() {
        show()
        compose.onNodeWithText("Request position").assertHeightIsAtLeast(56.dp).performClick()
        compose.onNodeWithText("Ring the collar").assertDoesNotExist()
        controls = controls.copy(hasBuzzer = true)
        compose.onNodeWithText("Ring the collar").assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(listOf("position", "ring"), clicks)
    }

    @Test
    fun `it says when the user can ask again`() {
        controls = controls.copy(restsUntil = now + 121.seconds)
        show()
        compose.onNodeWithText("Request position").assertIsNotEnabled()
        compose
            .onNodeWithText("You can ask again in 3 min, because the collar rests after it answers.")
            .assertExists()
        controls = controls.copy(restsUntil = now)
        compose.onNodeWithText("Request position").assertIsEnabled()
    }

    @Test
    fun `nobody has to look at the screen to know how it ends`() {
        news(sent.moveTo(CommandStatus.FAILED, now))
        show()
        news(sent)
        compose.onNodeWithText("Sent. Waiting for the answer.").assertExists()
        compose.onNodeWithText("Request position").assertIsNotEnabled()
        assertEquals(emptyList(), felt)
        news(sent.moveTo(CommandStatus.ANSWERED, now + 5.seconds))
        compose.onNodeWithText("Request position").assertIsEnabled()
        news(sent.moveTo(CommandStatus.EXPIRED, now + 90.seconds))
        assertEquals(listOf(HapticFeedbackType.Confirm, HapticFeedbackType.Reject), felt)
    }
}
