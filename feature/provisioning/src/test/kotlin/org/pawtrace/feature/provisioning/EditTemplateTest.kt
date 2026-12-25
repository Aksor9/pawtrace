package org.pawtrace.feature.provisioning

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.feature.provisioning.template.EditTemplateScreen
import org.pawtrace.feature.provisioning.template.EditTemplateViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import org.pawtrace.core.designsystem.R as DesignR

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class EditTemplateTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = InMemorySettingsRepository()

    private fun text(
        @StringRes id: Int,
    ) = context.getString(id)

    private fun open(template: NodeTemplate) {
        val viewModel = EditTemplateViewModel(template, settings)
        compose.setContent {
            PawTraceTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                EditTemplateScreen(state, viewModel::onEvent, {})
            }
        }
        compose.waitForIdle()
    }

    private fun current(): AppSettings = runBlocking { settings.settings.first() }

    private fun switch(
        @StringRes title: Int,
    ) {
        compose.onNode(hasText(text(title)) and isToggleable()).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun check(option: String) {
        compose.onNodeWithText(option).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun click(
        @StringRes id: Int,
    ) {
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun write(
        old: String,
        new: String,
    ) {
        compose.onNodeWithText(old).performScrollTo().performTextReplacement(new)
        compose.waitForIdle()
    }

    @Test
    fun `what the user turns off is not written`() {
        open(NodeTemplate.REPEATER)
        compose.onAllNodesWithText(text(DesignR.string.field_bell)).assertCountEquals(0)
        switch(DesignR.string.field_role)
        assertEquals(
            setOf(NodeField.POSITION_BROADCAST, NodeField.GPS_UPDATE, NodeField.DEVICE_TELEMETRY),
            current()[Defaults.TPL_REPEATER_FIELDS],
        )
        compose.onAllNodesWithText(text(R.string.template_choose_role)).assertCountEquals(0)
        switch(DesignR.string.field_role)
        assertEquals(NodeTemplate.REPEATER.fields.toSet(), current()[Defaults.TPL_REPEATER_FIELDS])
    }

    @Test
    fun `each number is saved as soon as it is right`() {
        open(NodeTemplate.TRACKER)
        write("60", "7200")
        assertEquals(7200, current()[Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS])
        compose.onNodeWithText(context.getString(R.string.value_every, "2 h")).performScrollTo().assertIsDisplayed()
        write("7200", "3")
        assertEquals(7200, current()[Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS], "It is out of the range")
        write("3", "15")
        assertEquals(15, current()[Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS])
        compose.onNodeWithText(text(R.string.template_slow_gps)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the role and what goes with each position`() {
        open(NodeTemplate.TRACKER)
        click(R.string.template_choose_role)
        click(DesignR.string.role_sensor)
        assertEquals(NodeRole.SENSOR, current()[Defaults.TPL_TRACKER_ROLE])
        check("Speed")
        check("Message number")
        val expected =
            Defaults.TPL_TRACKER_POSITION_FLAGS.default - PositionFlag.SPEED + PositionFlag.SEQ_NO
        assertEquals(expected, current()[Defaults.TPL_TRACKER_POSITION_FLAGS])
    }

    @Test
    fun `the user can go back to the usual values`() {
        open(NodeTemplate.GATEWAY)
        compose.onAllNodesWithText(text(R.string.template_reset)).assertCountEquals(0)
        write("90", "300")
        click(R.string.template_reset)
        compose.onNodeWithText(text(R.string.template_reset_yes)).performClick()
        compose.waitForIdle()
        assertEquals(AppSettings.DEFAULT, current())
        compose.onNodeWithText("90").performScrollTo().assertIsDisplayed()
    }
}
