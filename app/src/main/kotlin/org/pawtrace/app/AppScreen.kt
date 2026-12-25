package org.pawtrace.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import org.pawtrace.app.world.Stage
import org.pawtrace.feature.gateways.GatewaySetupRoute
import org.pawtrace.feature.onboarding.WelcomeRoute
import org.pawtrace.feature.settings.usage.UsageRoute

/** What the app shows, which depends on the animals that the user chose. */
@Composable
internal fun AppScreen(
    stage: Stage,
    onLeaveDemo: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isUnderBanner = stage is Stage.Inside && stage.world.isSimulated
    SystemBars(if (isUnderBanner) colors.onTertiary else colors.onBackground, colors.onBackground)
    when (stage) {
        // It takes less than a blink.
        is Stage.Loading -> {}

        is Stage.Welcome -> {
            WelcomeRoute()
        }

        is Stage.Inside -> {
            // Nothing that a screen remembers goes from one world to another.
            key(stage.world.id) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner()) {
                    if (isUnderBanner) UnderDemoBanner(onLeaveDemo, content) else content()
                }
            }
        }
    }
}

/** The first time, the user says what the app is for and connects their node, or leaves it for later. */
@Composable
internal fun AfterSetup(
    viewModel: SetupViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    when (step) {
        // It takes less than a blink.
        null -> {}

        SetupStep.USAGE -> {
            UsageRoute(Modifier.safeDrawingPadding(), onContinue = viewModel::onNext)
        }

        SetupStep.GATEWAY -> {
            GatewaySetupRoute(viewModel::onNext)
        }

        SetupStep.DONE -> {
            content()
        }
    }
}

@Composable
private fun UnderDemoBanner(
    onLeaveDemo: () -> Unit,
    content: @Composable () -> Unit,
) = Column {
    DemoBanner(onLeaveDemo)
    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) { content() }
}
