package org.pawtrace.core.domain.command

import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.NodePin

/**
 * How the Bluetooth of the collar is after this command, from how it is [now]. It is never on for anyone who comes
 * near.
 *
 * @param own the PIN that it has from now on, if it needs one.
 */
internal fun CommandRecord.bluetooth(
    now: BluetoothAccess,
    own: NodePin,
): BluetoothAccess =
    if (type == CommandType.TURN_OFF_BLUETOOTH) now.copy(isOn = false) else now.copy(isOn = true).securedWith(own)
