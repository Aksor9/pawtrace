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
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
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
    nearby(state.search, actions)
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

/** What the search finds (RF-CON-01). */
private fun LazyListScope.nearby(
    search: SearchUiState,
    actions: GatewaysActions,
) {
    item("search") { SearchHeader(search, actions) }
    items(search.found.orEmpty(), key = { it.target.address }) { gateway ->
        val fallback = stringResource(R.string.nameless)
        NearbyRow(gateway) { actions.onEvent(GatewaysUiEvent.NearbyClicked(gateway, fallback)) }
    }
    if (search.found?.isEmpty() == true && !search.isRunning) {
        item("nothing") {
            Text(stringResource(R.string.search_empty), Modifier.padding(horizontal = Spacing.Medium))
        }
    }
}

@Composable
private fun SearchHeader(
    search: SearchUiState,
    actions: GatewaysActions,
) = Column(Modifier.fillMaxWidth().padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    Text(
        stringResource(R.string.nearby),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    search.error?.let { error ->
        Problem(error) { actions.solve(it, GatewaysUiEvent.SearchClicked) }
    }
    if (search.isRunning) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.searching), Modifier.weight(1f))
            TextButton(
                { actions.onEvent(GatewaysUiEvent.StopSearchClicked) },
                Modifier.heightIn(min = TouchTarget.Minimum),
            ) { Text(stringResource(R.string.gateway_search_stop)) }
        }
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (search.error == null) {
        ActionButtonLarge(
            stringResource(if (search.found == null) R.string.search else R.string.search_again),
            { actions.onEvent(GatewaysUiEvent.SearchClicked) },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NearbyRow(
    gateway: NearbyGateway,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = {
        val signal = stringResource(signalText(gateway.rssi), gateway.rssi)
        Text(stringResource(R.string.nearby_details, signal, gateway.target.address))
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(gateway.name ?: stringResource(R.string.nameless), style = MaterialTheme.typography.titleMedium) }

private fun signalText(rssi: Int): Int =
    when {
        rssi >= STRONG_DBM -> R.string.gateway_signal_strong
        rssi >= FAIR_DBM -> R.string.gateway_signal_fair
        else -> R.string.gateway_signal_weak
    }

private const val STRONG_DBM = -65
private const val FAIR_DBM = -85
