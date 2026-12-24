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
        is ConnectionState.Connecting -> stringResource(R.string.connection_connecting)
        is ConnectionState.Bonding -> stringResource(R.string.connection_connecting)
        is ConnectionState.Handshaking -> stringResource(R.string.connection_connecting)
        is ConnectionState.Ready -> stringResource(R.string.connection_ready)
        is ConnectionState.Incompatible -> stringResource(R.string.connection_incompatible)
        is ConnectionState.Reconnecting -> stringResource(R.string.connection_reconnecting, attempt)
        is ConnectionState.Disconnecting -> stringResource(R.string.connection_disconnecting)
        is ConnectionState.Failed -> stringResource(cause.text)
    }

private val ConnectionFailure.text: Int
    get() =
        when (this) {
            ConnectionFailure.BLUETOOTH_OFF -> R.string.connection_bluetooth_off
            ConnectionFailure.PERMISSION_REVOKED -> R.string.connection_no_permission
            ConnectionFailure.WRONG_PIN -> R.string.connection_wrong_pin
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
            is ConnectionState.Reconnecting -> StatusTone.WARNING
            else -> StatusTone.NEUTRAL
        }
