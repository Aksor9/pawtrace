package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.Config.BluetoothConfig
import org.meshtastic.proto.Config.BluetoothConfig.PairingMode
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.ProtocolProfile

/** The firmware keeps the PIN as a number, and Bluetooth asks for it with its zeros. */
internal fun BluetoothConfig.access(profile: ProtocolProfile): BluetoothAccess =
    when (mode) {
        PairingMode.NO_PIN -> {
            BluetoothAccess(enabled, BluetoothLock.NONE)
        }

        PairingMode.FIXED_PIN -> {
            val digits = Integer.toUnsignedString(fixed_pin).padStart(profile.factoryPin.length, '0')
            BluetoothAccess.fixed(enabled, NodePin(digits), profile)
        }

        PairingMode.RANDOM_PIN -> {
            BluetoothAccess(enabled, BluetoothLock.SCREEN_PIN)
        }
    }

/** The rest goes back as it came. */
internal fun BluetoothConfig.with(access: BluetoothAccess): BluetoothConfig =
    newBuilder()
        .apply {
            enabled = access.isOn
            mode =
                when (access.lock) {
                    BluetoothLock.NONE -> PairingMode.NO_PIN
                    BluetoothLock.FACTORY_PIN, BluetoothLock.OWN_PIN -> PairingMode.FIXED_PIN
                    BluetoothLock.SCREEN_PIN -> PairingMode.RANDOM_PIN
                }
            access.pin?.let { fixed_pin = it.reveal().toInt() }
        }.build()
