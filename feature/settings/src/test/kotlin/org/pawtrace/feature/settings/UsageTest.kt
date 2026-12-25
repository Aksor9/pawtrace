package org.pawtrace.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.usage.UsageRoute
import org.pawtrace.feature.settings.usage.UsageViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class UsageTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stored = InMemorySettingsRepository()

    /** When the phone has no room. */
    private var failure: AppError? = null
    private val settings =
        object : SettingsRepository by stored {
            override suspend fun update(change: (AppSettings) -> AppSettings) =
                failure?.let { AppResult.Err(it) } ?: stored.update(change)
        }
    private var continued = 0

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun now() = runBlocking { stored.settings.first() }

    private fun open(isFirstTime: Boolean = false) {
        val viewModel = UsageViewModel(settings)
        val onContinue: (() -> Unit)? = if (isFirstTime) ({ continued++ }) else null
        compose.setContent { PawTraceTheme { UsageRoute(onContinue = onContinue, viewModel = viewModel) } }
    }

    private fun option(
        @StringRes id: Int,
    ) = compose.onNode(hasText(text(id)) and isSelectable())

    private fun click(
        @StringRes id: Int,
    ) = compose.onNodeWithText(text(id)).performClick()

    @Test
    fun `a profile shows what it changes, and only then changes it`() {
        runBlocking { stored.set(Defaults.ALERT_LEASH_DISTANCE_M, 77) }
        val before = now()
        open()
        option(R.string.usage_livestock).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.usage_change, "77 m", "2 km")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.usage_alerts)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.usage_collars)).performScrollTo().assertIsDisplayed()
        assertEquals(before, now())

        click(R.string.usage_apply)
        val applied = text(R.string.usage_applied, text(R.string.usage_livestock))
        compose.onNodeWithText(applied).performScrollTo().assertIsDisplayed()
        option(R.string.usage_livestock).assertIsSelected()
        assertEquals(UsageProfile.LIVESTOCK, now()[Defaults.UI_USAGE_PROFILE])
        assertEquals(2_000, now()[Defaults.ALERT_LEASH_DISTANCE_M])

        compose.onNodeWithText(text(R.string.usage_undo)).performScrollTo().performClick()
        compose.onNodeWithText(applied).assertDoesNotExist()
        assertEquals(before, now())
    }

    @Test
    fun `it says if nothing changes`() {
        open()
        option(R.string.usage_hiking).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.usage_no_changes)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `what could not be stored can be tried again`() {
        failure = AppError.Storage("save settings")
        open()
        option(R.string.usage_hunting).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.usage_outing)).performScrollTo().assertIsDisplayed()
        click(R.string.usage_apply)
        compose.onNodeWithText(text(AppError.Storage("save settings").message)).assertIsDisplayed()
        assertEquals(AppSettings.DEFAULT, now())
        failure = null
        compose.onNodeWithText(text(SuggestedAction.RETRY.label)).performClick()
        compose.waitForIdle()
        assertEquals(UsageProfile.HUNTING, now()[Defaults.UI_USAGE_PROFILE])
    }

    @Test
    fun `the first time, the user goes on with a profile or without it`() {
        open(isFirstTime = true)
        click(R.string.usage_later)
        assertEquals(1, continued)
        option(R.string.usage_rescue).performScrollTo().performClick()
        click(R.string.usage_apply)
        click(R.string.usage_continue)
        assertEquals(2, continued)
    }

    @Test
    fun `the user can see everything that a profile decides`() {
        val shown = SettingsSection.entries.flatMap { it.entries(isAdvanced = true) }.map { it.setting }
        assertEquals(emptyList(), UsageProfiles.settings - shown.toSet())
    }
}
