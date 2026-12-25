package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState

/** How the connection with the gateway goes (RF-CON-07). */
@Composable
fun ConnectionChip(
    connection: ConnectionState,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) = StatusChip(connectionText(connection), painterResource(connection.icon), connection.tone, modifier, onClick)

/** The same without the chip. */
@Composable
fun connectionText(connection: ConnectionState): String =
    when (connection) {
        is ConnectionState.Idle -> stringResource(R.string.connection_idle)
        is ConnectionState.Scanning -> stringResource(R.string.connection_scanning)
        is ConnectionState.Ready -> stringResource(R.string.connection_ready)
        is ConnectionState.Incompatible -> stringResource(R.string.connection_incompatible)
        is ConnectionState.SettingUp -> stringResource(R.string.connection_setting_up)
        is ConnectionState.Active -> connectingText(connection.failures)
        is ConnectionState.Disconnecting -> stringResource(R.string.connection_disconnecting)
        is ConnectionState.Failed -> stringResource(connection.cause.text)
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
            is ConnectionState.Ready, is ConnectionState.SettingUp -> R.drawable.ic_signal
            is ConnectionState.Failed, is ConnectionState.Incompatible -> R.drawable.ic_warning
            is ConnectionState.Idle, is ConnectionState.Disconnecting -> R.drawable.ic_signal_off
            else -> R.drawable.ic_sync
        }

private val ConnectionState.tone: StatusTone
    get() =
        when (this) {
            is ConnectionState.Ready, is ConnectionState.SettingUp -> StatusTone.GOOD
            is ConnectionState.Failed, is ConnectionState.Incompatible -> StatusTone.CRITICAL
            is ConnectionState.Active -> if (failures == 0) StatusTone.NEUTRAL else StatusTone.WARNING
            else -> StatusTone.NEUTRAL
        }
