package org.pawtrace.feature.settings

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import org.pawtrace.feature.settings.usage.UsageScreen
import org.pawtrace.feature.settings.usage.UsageUiState
import org.pawtrace.feature.settings.usage.usage

class UsageScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private fun captureUsage(
        name: String,
        state: UsageUiState,
        height: Dp = 720.dp,
    ) = capture("usage-$name") { UsageScreen(state, {}, Modifier.height(height), onBack = {}, onContinue = {}) }

    @Test
    fun loading() = captureUsage("loading", UsageUiState.Loading)

    @Test
    fun nothingChosen() = captureUsage("empty", AppSettings.DEFAULT.usage(wanted = null, error = null))

    @Test
    fun preview() =
        captureUsage("preview", AppSettings.DEFAULT.usage(UsageProfile.LIVESTOCK, error = null), height = 1_800.dp)

    @Test
    fun failed() {
        val state = AppSettings.DEFAULT.usage(UsageProfile.HIKING, AppError.Storage("save settings"))
        captureUsage("error", state, height = 1_000.dp)
    }

    @Test
    fun chosen() {
        val settings = UsageProfiles.choose(UsageProfile.RESCUE, AppSettings.DEFAULT)
        captureUsage("chosen", settings.usage(wanted = null, error = null), height = 800.dp)
    }
}
