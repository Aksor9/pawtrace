package org.pawtrace.feature.gateways

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SearchActions
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.nearbyNodes
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.designsystem.R as DesignR

@Composable
internal fun GatewaysScreen(
    state: GatewaysUiState,
    actions: GatewaysActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.gateways_title), onBack = onBack)
    GatewaysContent(state, actions)
}

@Composable
internal fun GatewaysContent(
    state: GatewaysUiState,
    actions: GatewaysActions,
    modifier: Modifier = Modifier,
) = Box(modifier) {
    when {
        state.isLoading -> SkeletonList()
        state.isDemo -> EmptyState(stringResource(R.string.gateways_demo), stringResource(R.string.gateways_demo_text))
        else -> Gateways(state, actions)
    }
}

@Composable
private fun Gateways(
    state: GatewaysUiState,
    actions: GatewaysActions,
) = LazyColumn(Modifier.fillMaxWidth()) {
    state.error?.let { error ->
        item("error") {
            Box(Modifier.padding(Spacing.Medium)) {
                Problem(error) { actions.onEvent(GatewaysUiEvent.ErrorDismissed) }
            }
        }
    }
    if (state.saved.isEmpty()) {
        item("none") {
            EmptyState(
                stringResource(R.string.none),
                stringResource(R.string.none_text),
                icon = painterResource(DesignR.drawable.ic_signal),
            )
        }
    } else {
        items(state.saved, key = { it.gateway.id.value }) { SavedGatewayCard(it, actions) }
    }
    nearbyNodes(
        state.search,
        SearchActions(
            onStart = { actions.onEvent(GatewaysUiEvent.SearchClicked) },
            onStop = { actions.onEvent(GatewaysUiEvent.StopSearchClicked) },
            onSolve = { actions.solve(it, GatewaysUiEvent.SearchClicked) },
            onChoose = { gateway, name -> actions.onEvent(GatewaysUiEvent.NearbyClicked(gateway, name)) },
        ),
    )
    item("address") {
        TextButton(
            { actions.openDialog(GatewaysDialog.Address) },
            Modifier
                .padding(
                    horizontal = Spacing.Small,
                    vertical = Spacing.Medium,
                ).heightIn(min = TouchTarget.Critical),
        ) { Text(stringResource(R.string.add_address), style = MaterialTheme.typography.titleMedium) }
    }
}
