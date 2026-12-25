package org.pawtrace.feature.onboarding

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest

class WelcomeScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private fun captureScreen(
        name: String,
        state: WelcomeUiState,
    ) = capture(name) { WelcomeScreen(state, {}, Modifier.height(900.dp)) }

    @Test
    fun welcome() = captureScreen("welcome", WelcomeUiState())

    @Test
    fun error() = captureScreen("error", WelcomeUiState(error = AppError.Storage("write")))
}
