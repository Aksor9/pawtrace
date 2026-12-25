package org.pawtrace.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.AppLanguage
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.home.SettingsRoute
import org.pawtrace.feature.settings.home.SettingsViewModel
import org.pawtrace.feature.settings.section.SectionRoute
import org.pawtrace.feature.settings.section.SectionViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class SettingsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stored = InMemorySettingsRepository()

    /** When the phone has no room. */
    private var failure: AppError? = null
    private val settings =
        object : SettingsRepository by stored {
            override suspend fun <T : Any> set(
                setting: Setting<T>,
                value: T,
            ) = failure?.let { AppResult.Err(it) } ?: stored.set(setting, value)
        }
    private val opened = mutableListOf<Any>()

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun now() = runBlocking { stored.settings.first() }

    private fun openMenu() {
        val viewModel = SettingsViewModel(settings)
        val links =
            SettingsLinks(
                onBack = { opened += "back" },
                onOpenUsage = { opened += "usage" },
                onOpenSection = { opened += it },
                onOpenProtocol = { opened += "protocol" },
                onOpenPrivacy = { opened += "privacy" },
                onOpenAbout = { opened += "about" },
            )
        compose.setContent { PawTraceTheme { SettingsRoute(links, viewModel = viewModel) } }
    }

    private fun open(section: SettingsSection) {
        val viewModel = SectionViewModel(section, settings)
        compose.setContent { PawTraceTheme { SectionRoute(section, {}, viewModel = viewModel) } }
    }

    private fun touch(
        @StringRes text: Int,
        vararg args: Any,
    ) = compose.onNodeWithText(text(text, *args)).performClick()

    // The menu

    @Test
    fun `the menu hides what most people do not need`() {
        openMenu()
        compose.onNodeWithText(text(R.string.section_nodes)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.protocol_title)).assertDoesNotExist()
        touch(R.string.section_alerts)

        compose.onNodeWithText(text(R.string.settings_advanced)).performScrollTo().performClick()
        assertEquals(true, now()[Defaults.UI_ADVANCED_SETTINGS])
        compose.onNodeWithText(text(R.string.section_nodes)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.protocol_title)).performScrollTo().performClick()
        assertEquals(listOf<Any>(SettingsSection.ALERTS, SettingsSection.NODES, "protocol"), opened)
    }

    @Test
    fun `a switch that cannot be stored says so`() {
        failure = AppError.Storage("settings")
        openMenu()
        compose.onNodeWithText(text(R.string.settings_advanced)).performScrollTo().performClick()
        val message = text(AppError.Storage("settings").message)
        compose.onNodeWithText(message).performScrollTo().assertIsDisplayed()
        assertEquals(false, now()[Defaults.UI_ADVANCED_SETTINGS])

        failure = null
        compose.onNodeWithText(text(SuggestedAction.RETRY.label)).performScrollTo().performClick()
        compose.onNodeWithText(message).assertDoesNotExist()
        assertEquals(true, now()[Defaults.UI_ADVANCED_SETTINGS])
    }

    // A section

    @Test
    fun `an option is stored at once`() {
        open(SettingsSection.APPEARANCE)
        touch(R.string.set_ui_language)
        touch(R.string.option_language_es)
        assertEquals(AppLanguage.ES, now()[Defaults.UI_LANGUAGE])

        // And it always says how to go back.
        val usual = text(R.string.option_language_system)
        compose.onNodeWithText(text(R.string.settings_changed, usual), substring = true).assertIsDisplayed()
        touch(R.string.set_ui_language)
        touch(R.string.settings_use_default, usual)
        assertEquals(AppLanguage.SYSTEM, now()[Defaults.UI_LANGUAGE])
    }

    @Test
    fun `where the app starts is not a choice to go back to`() {
        runBlocking { stored.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.COLLARS) }
        open(SettingsSection.DEMO)
        val start = AnimalSource.UNDECIDED.name
        compose.onNodeWithText(start, substring = true).assertDoesNotExist()
        touch(R.string.set_demo_animal_source)
        compose.onNodeWithText(start, substring = true).assertDoesNotExist()
        touch(R.string.option_source_simulator)
        assertEquals(AnimalSource.SIMULATOR, now()[Defaults.DEMO_ANIMAL_SOURCE])
    }

    @Test
    fun `a switch is stored at once`() {
        open(SettingsSection.APPEARANCE)
        touch(R.string.set_ui_keep_screen_on)
        assertEquals(true, now()[Defaults.UI_KEEP_SCREEN_ON])
        touch(R.string.set_ui_keep_screen_on)
        assertEquals(false, now()[Defaults.UI_KEEP_SCREEN_ON])
    }

    @Test
    fun `what could not be stored can be tried again`() {
        failure = AppError.Storage("settings")
        open(SettingsSection.APPEARANCE)
        touch(R.string.set_ui_keep_screen_on)
        assertEquals(false, now()[Defaults.UI_KEEP_SCREEN_ON])
        failure = null
        touch(SuggestedAction.RETRY.label)
        assertEquals(true, now()[Defaults.UI_KEEP_SCREEN_ON])
        compose.onNodeWithText(text(AppError.Storage("settings").message)).assertDoesNotExist()
    }

    @Test
    fun `a number is stored when it is valid`() {
        open(SettingsSection.ALERTS)
        touch(R.string.set_alert_leash_distance_m)
        compose.onNodeWithText(text(R.string.settings_save)).assertIsEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("1")
        compose.onNodeWithText(text(R.string.settings_save)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("1500")
        touch(R.string.settings_save)
        assertEquals(1_500, now()[Defaults.ALERT_LEASH_DISTANCE_M])
        compose.onNodeWithText("1.5 km", substring = true).assertIsDisplayed()
    }

    @Test
    fun `closing changes nothing`() {
        open(SettingsSection.ALERTS)
        touch(R.string.set_alert_leash_distance_m)
        compose.onNode(hasSetTextAction()).performTextReplacement("1500")
        touch(R.string.settings_close)
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(Defaults.ALERT_LEASH_DISTANCE_M.default, now()[Defaults.ALERT_LEASH_DISTANCE_M])
    }
}
