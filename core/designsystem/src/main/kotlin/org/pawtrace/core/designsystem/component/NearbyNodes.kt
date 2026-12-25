package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeSearch

/** The nodes that are close to the phone, with the button that looks for them (RF-CON-01). */
fun LazyListScope.nearbyNodes(
    search: NodeSearch,
    actions: SearchActions,
) {
    item("search") { SearchHeader(search, actions) }
    items(search.found.orEmpty(), key = { it.target.address }) { node ->
        val name = node.name ?: stringResource(R.string.node_nameless)
        NearbyRow(node, name) { actions.onChoose(node, name) }
    }
    if (search.found?.isEmpty() == true && !search.isRunning) {
        item("nothing") {
            Text(stringResource(R.string.nearby_none), Modifier.padding(horizontal = Spacing.Medium))
        }
    }
}

@Composable
private fun SearchHeader(
    search: NodeSearch,
    actions: SearchActions,
) = Column(Modifier.fillMaxWidth().padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
    Text(
        stringResource(R.string.nearby_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    search.error?.let { Problem(it, actions.onSolve) }
    if (search.isRunning) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.nearby_searching), Modifier.weight(1f))
            TextButton(actions.onStop, Modifier.heightIn(min = TouchTarget.Minimum)) {
                Text(stringResource(R.string.nearby_stop))
            }
        }
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (search.error == null) {
        ActionButtonLarge(
            stringResource(if (search.found == null) R.string.nearby_search else R.string.nearby_search_again),
            actions.onStart,
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NearbyRow(
    node: NearbyGateway,
    name: String,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = {
        val signal = stringResource(signalText(node.rssi), node.rssi)
        Text(stringResource(R.string.nearby_details, signal, node.target.address))
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(name, style = MaterialTheme.typography.titleMedium) }

private fun signalText(rssi: Int): Int =
    when {
        rssi >= STRONG_DBM -> R.string.nearby_signal_strong
        rssi >= FAIR_DBM -> R.string.nearby_signal_fair
        else -> R.string.nearby_signal_weak
    }

private const val STRONG_DBM = -65
private const val FAIR_DBM = -85
