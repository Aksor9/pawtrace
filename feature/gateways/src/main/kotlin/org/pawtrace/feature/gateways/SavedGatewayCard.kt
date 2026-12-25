package org.pawtrace.feature.gateways

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ConnectionChip
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.designsystem.R as DesignR

/** One gateway, with what the user can do with it (RF-CON-05). */
@Composable
internal fun SavedGatewayCard(
    saved: SavedGateway,
    actions: GatewaysActions,
) = Card(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium, vertical = Spacing.XSmall),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer),
) {
    val gateway = saved.gateway
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        Text(gateway.displayName, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(details(gateway), color = MaterialTheme.colorScheme.onSurfaceVariant)
        saved.connection?.let { connection ->
            ConnectionChip(connection)
            Explanation(connection, gateway.target) {
                actions.solve(it, GatewaysUiEvent.ConnectClicked(gateway.id))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            if (saved.connection == null || saved.connection.isDeadEnd) {
                Action(R.string.connect) { actions.onEvent(GatewaysUiEvent.ConnectClicked(gateway.id)) }
            } else if (saved.connection !is ConnectionState.Failed) {
                Action(R.string.disconnect) { actions.onEvent(GatewaysUiEvent.DisconnectClicked) }
            }
            if (!gateway.isDefault) {
                Action(R.string.make_default) { actions.onEvent(GatewaysUiEvent.DefaultClicked(gateway.id)) }
            }
            if (gateway.target is GatewayTarget.Ble) {
                Action(DesignR.string.pin_show) { actions.askPin(gateway.id) }
            }
            Action(R.string.forget) { actions.openDialog(GatewaysDialog.Forget(gateway.id, gateway.displayName)) }
        }
    }
}

/** It failed, and the explanation has no button that tries again. */
private val ConnectionState.isDeadEnd: Boolean
    get() = this is ConnectionState.Failed && cause.error.suggestedAction == SuggestedAction.DISMISS

@Composable
private fun Action(
    @StringRes text: Int,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) { Text(stringResource(text)) }

@Composable
private fun details(gateway: Gateway): String {
    val address =
        when (val target = gateway.target) {
            is GatewayTarget.Ble -> stringResource(R.string.by_bluetooth, target.address)
            is GatewayTarget.Tcp -> stringResource(R.string.by_network, target.host, target.port)
            is GatewayTarget.Usb, is GatewayTarget.Simulated -> ""
        }
    return if (gateway.isDefault) stringResource(R.string.default_details, address) else address
}

/** Why it does not work, or what the user has to do now (RF-CON-02, RF-CON-10). */
@Composable
private fun Explanation(
    connection: ConnectionState,
    target: GatewayTarget,
    solve: (SuggestedAction) -> Unit,
) {
    if (connection is ConnectionState.Bonding) {
        Text(stringResource(DesignR.string.node_pin_help))
    } else if (connection is ConnectionState.Failed) {
        Problem(connection.cause.error, solve)
    } else if (connection is ConnectionState.Incompatible) {
        connection.problems.sorted().forEach { Problem(it.error, solve) }
    } else if (connection is ConnectionState.Ready) {
        if (connection.gateway.isFirmwareUntested) {
            Notice(stringResource(R.string.firmware_untested, connection.gateway.firmware))
        }
        if (connection.gateway.bluetooth?.isOpen == true) Notice(stringResource(R.string.gateway_open))
    } else if (connection is ConnectionState.Active && connection.failures >= FAILURES_BEFORE_HELP) {
        val isBluetooth = target is GatewayTarget.Ble
        Text(stringResource(if (isBluetooth) AppError.GatewayUnreachable.message else R.string.network_help))
    }
}

/** One can be a coincidence. */
private const val FAILURES_BEFORE_HELP = 2
