package org.pawtrace.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryProtocolProfiles
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.pawtrace.feature.settings.protocol.ProtocolProgress
import org.pawtrace.feature.settings.protocol.ProtocolRoute
import org.pawtrace.feature.settings.protocol.ProtocolUiEvent
import org.pawtrace.feature.settings.protocol.ProtocolUiState
import org.pawtrace.feature.settings.protocol.ProtocolViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** For the nodes with a firmware of their own (RF-CFG-05). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class ProtocolTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val profiles = InMemoryProtocolProfiles()
    private val files = InMemoryTextFiles()
    private val viewModel by lazy { ProtocolViewModel(profiles, files, FakeClock(Samples.START)) }
    private val usual = DefaultProtocolProfile.value

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun open() {
        compose.setContent { PawTraceTheme { ProtocolRoute({}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun touch(
        @StringRes id: Int,
        vararg args: Any,
    ) = compose.onNodeWithText(text(id, *args)).performClick()

    private fun touchField(
        @StringRes title: Int,
    ) = compose.onNodeWithText(text(title)).performScrollTo().performClick()

    private val state get() = assertIs<ProtocolUiState.Content>(viewModel.state.value)

    @Test
    fun `a value waits for the next start and can go back`() {
        open()
        compose.onNodeWithText(text(R.string.protocol_next_start)).assertDoesNotExist()
        touchField(R.string.profile_tcp_port)
        compose.onNode(hasSetTextAction()).performTextReplacement("70000")
        compose.onNodeWithText(text(R.string.protocol_wrong)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_save)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("4404")
        touch(R.string.settings_save)

        assertEquals(usual.copy(tcpPort = 4404), profiles.chosen.value)
        compose.onNodeWithText(text(R.string.protocol_next_start)).performScrollTo().assertIsDisplayed()
        touchField(R.string.profile_tcp_port)
        touch(R.string.settings_use_default, "${usual.tcpPort}")
        assertEquals(usual, profiles.chosen.value)
        compose.onNodeWithText(text(R.string.protocol_next_start)).assertDoesNotExist()
    }

    @Test
    fun `all of it can go back, after asking`() {
        profiles.chosen.value = usual.copy(tcpPort = 4404, bleMtu = 300)
        open()
        touch(R.string.protocol_reset)
        compose.onNodeWithText(text(R.string.protocol_reset_text)).assertIsDisplayed()
        compose
            .onNode(hasText(text(R.string.protocol_reset)) and hasAnyAncestor(isDialog()))
            .performClick()
        assertEquals(usual, profiles.chosen.value)
        compose.onNodeWithText(text(R.string.protocol_reset)).assertDoesNotExist()
    }

    @Test
    fun `it goes to a file and comes back from it`() {
        val other = usual.copy(tcpPort = 4404)
        profiles.chosen.value = other
        open()
        viewModel.onEvent(ProtocolUiEvent.FileChosen("content://cloud/7"))
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.protocol_saved)).assertIsDisplayed()
        assertEquals(AppResult.Ok(other), ProtocolProfile.fromJson(files.files.getValue("content://cloud/7")))

        profiles.chosen.value = usual
        viewModel.onEvent(ProtocolUiEvent.FilePicked("content://cloud/7"))
        compose.waitForIdle()
        assertEquals(other, profiles.chosen.value)
        assertEquals(ProtocolProgress.None, state.progress)
    }

    @Test
    fun `a file of something else changes nothing`() {
        files.files["content://cloud/8"] = "{\"tcpPort\": 4404}"
        open()
        viewModel.onEvent(ProtocolUiEvent.FilePicked("content://cloud/8"))
        compose.waitForIdle()
        assertIs<ProtocolProgress.Failed>(state.progress)
        assertEquals(usual, profiles.chosen.value)

        viewModel.onEvent(ProtocolUiEvent.FilePicked("content://nowhere"))
        compose.waitForIdle()
        assertIs<ProtocolProgress.Failed>(state.progress)
        files.files["content://nowhere"] = usual.copy(tcpPort = 4404).toJson()
        viewModel.onEvent(ProtocolUiEvent.FilePicked("content://nowhere"))
        compose.waitForIdle()
        assertEquals(4404, profiles.chosen.value.tcpPort)
        assertEquals(ProtocolProgress.None, state.progress)
    }
}
