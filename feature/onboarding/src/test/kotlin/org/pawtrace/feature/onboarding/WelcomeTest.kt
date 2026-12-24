package org.pawtrace.feature.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class WelcomeTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings = InMemorySettingsRepository()

    private fun show(repository: SettingsRepository = settings) {
        val viewModel = WelcomeViewModel(repository)
        compose.setContent { PawTraceTheme { WelcomeRoute(viewModel = viewModel) } }
    }

    private fun assertChosen(source: AnimalSource) =
        runTest { assertEquals(source, settings.settings.first()[Defaults.DEMO_ANIMAL_SOURCE]) }

    @Test
    fun `it warns before the user decides`() {
        show()
        compose.onNodeWithText("does not guarantee", substring = true).performScrollTo().assertIsDisplayed()
        assertChosen(AnimalSource.UNDECIDED)
    }

    @Test
    fun `the demo mode is one touch away`() {
        show()
        compose.onNodeWithText("Try the demo mode").performScrollTo().performClick()
        assertChosen(AnimalSource.SIMULATOR)
    }

    @Test
    fun `the user can choose again after leaving the demo`() {
        show()
        compose.onNodeWithText("Try the demo mode").performScrollTo().performClick()
        compose.onNodeWithText("Use my collars").performScrollTo().performClick()
        assertChosen(AnimalSource.COLLARS)
    }

    @Test
    fun `the user can start with their collars`() {
        show()
        compose.onNodeWithText("Use my collars").performScrollTo().performClick()
        assertChosen(AnimalSource.COLLARS)
    }

    @Test
    fun `if it cannot be stored the user can try again`() {
        val answer = CompletableDeferred<AppResult<Unit>>()
        show(
            object : SettingsRepository by settings {
                override suspend fun <T : Any> set(
                    setting: Setting<T>,
                    value: T,
                ) = answer.await()
            },
        )
        compose.onNodeWithText("Try the demo mode").performScrollTo().performClick()
        compose.onNodeWithText("Try the demo mode").assertIsNotEnabled()
        answer.complete(AppResult.Err(AppError.Storage("write")))
        compose.onNodeWithText("The phone could not save or read the data.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Try the demo mode").performScrollTo().performClick()
    }
}
