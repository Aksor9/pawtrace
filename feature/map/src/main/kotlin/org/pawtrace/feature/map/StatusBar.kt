package org.pawtrace.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.StatusChip
import org.pawtrace.core.designsystem.component.StatusTone
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import kotlin.time.Duration
import org.pawtrace.core.designsystem.R as DesignR

/** What the user must see at all times (RF-CON-07). */
@Composable
internal fun StatusBar(
    connection: ConnectionState,
    outingDuration: Duration?,
    onConnectionClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
    ) {
        StatusChip(connection.text(), painterResource(connection.icon), connection.tone, onClick = onConnectionClick)
        outingDuration?.let {
            val text = stringResource(R.string.outing_chip, durationText(it))
            StatusChip(text, painterResource(DesignR.drawable.ic_timer), StatusTone.NEUTRAL)
        }
    }
}

@Composable
private fun ConnectionState.text(): String =
    when (this) {
        is ConnectionState.Idle -> stringResource(R.string.connection_idle)
        is ConnectionState.Scanning -> stringResource(R.string.connection_scanning)
        is ConnectionState.Ready -> stringResource(R.string.connection_ready)
        is ConnectionState.Incompatible -> stringResource(R.string.connection_incompatible)
        is ConnectionState.Active -> connectingText(failures)
        is ConnectionState.Disconnecting -> stringResource(R.string.connection_disconnecting)
        is ConnectionState.Failed -> stringResource(cause.text)
    }

/** After a failure it keeps saying that it reconnects, also while it tries. */
@Composable
private fun connectingText(failures: Int): String =
    if (failures == 0) {
        stringResource(R.string.connection_connecting)
    } else {
        stringResource(R.string.connection_reconnecting, failures)
    }

private val ConnectionFailure.text: Int
    get() =
        when (this) {
            ConnectionFailure.BLUETOOTH_OFF -> R.string.connection_bluetooth_off
            ConnectionFailure.PERMISSION_REVOKED -> R.string.connection_no_permission
            ConnectionFailure.LOCAL_NETWORK_NOT_ALLOWED -> R.string.connection_no_local_network
            ConnectionFailure.WRONG_PIN -> R.string.connection_wrong_pin
            ConnectionFailure.PAIRING_OUTDATED -> R.string.connection_pairing_outdated
            ConnectionFailure.NOT_A_GATEWAY -> R.string.connection_not_a_gateway
            ConnectionFailure.FIRMWARE_TOO_OLD -> R.string.connection_firmware_too_old
        }

private val ConnectionState.icon: Int
    get() =
        when (this) {
            is ConnectionState.Ready -> DesignR.drawable.ic_signal
            is ConnectionState.Failed, is ConnectionState.Incompatible -> DesignR.drawable.ic_warning
            is ConnectionState.Idle, is ConnectionState.Disconnecting -> DesignR.drawable.ic_signal_off
            else -> DesignR.drawable.ic_sync
        }

private val ConnectionState.tone: StatusTone
    get() =
        when (this) {
            is ConnectionState.Ready -> StatusTone.GOOD
            is ConnectionState.Failed, is ConnectionState.Incompatible -> StatusTone.CRITICAL
            is ConnectionState.Active -> if (failures == 0) StatusTone.NEUTRAL else StatusTone.WARNING
            else -> StatusTone.NEUTRAL
        }
