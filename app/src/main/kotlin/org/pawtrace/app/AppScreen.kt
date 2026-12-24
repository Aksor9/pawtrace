package org.pawtrace.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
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
import org.pawtrace.app.navigation.AppNavigation
import org.pawtrace.app.world.Stage
import org.pawtrace.feature.gateways.GatewaySetupRoute
import org.pawtrace.feature.onboarding.WelcomeRoute

/** What the app shows, which depends on the animals that the user chose. */
@Composable
internal fun AppScreen(
    stage: Stage,
    onLeaveDemo: () -> Unit,
    content: @Composable () -> Unit = { AfterSetup { AppNavigation() } },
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

/** The first time, the user connects their node, or decides to do it later. */
@Composable
private fun AfterSetup(
    viewModel: SetupViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val isNeeded by viewModel.isNeeded.collectAsStateWithLifecycle()
    when (isNeeded) {
        // It takes less than a blink.
        null -> {}

        true -> {
            GatewaySetupRoute(viewModel::onDone)
        }

        false -> {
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
