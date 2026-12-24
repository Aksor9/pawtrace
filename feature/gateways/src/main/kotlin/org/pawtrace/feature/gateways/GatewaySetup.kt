package org.pawtrace.feature.gateways

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.mesh.ConnectionState

/**
 * The first time, before the map (UJ-01): the same as the gateways screen, with a way to go on.
 *
 * @param onDone also when the user prefers to connect the node another time.
 */
@Composable
fun GatewaySetupRoute(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GatewaysViewModel = hiltViewModel(),
) = WithDialogs(viewModel) { state, actions -> GatewaySetupScreen(state, actions, onDone, modifier) }

@Composable
internal fun GatewaySetupScreen(
    state: GatewaysUiState,
    actions: GatewaysActions,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val edges = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    Column(modifier.windowInsetsPadding(edges), horizontalAlignment = Alignment.CenterHorizontally) {
        TitleBar(stringResource(R.string.setup_title))
        GatewaysContent(state, actions, Modifier.weight(1f))
        if (state.saved.any { it.connection is ConnectionState.Ready }) {
            ActionButtonLarge(
                stringResource(R.string.setup_done),
                onDone,
                Modifier.fillMaxWidth().padding(Spacing.Medium),
            )
        } else {
            TextButton(onDone, Modifier.padding(Spacing.Small).heightIn(min = TouchTarget.Critical)) {
                Text(stringResource(R.string.setup_later), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
