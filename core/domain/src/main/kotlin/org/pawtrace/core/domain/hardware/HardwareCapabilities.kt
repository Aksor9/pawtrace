package org.pawtrace.core.domain.hardware

import org.pawtrace.core.model.PositionFlag

/** What a model of tracker can do, to adapt the template, the commands and the estimates to it. */
public data class HardwareCapabilities(
    /** Name of the model in Meshtastic, or `null` for [CONSERVATIVE]. */
    public val hwModel: String?,
    /** The values were checked with a real device, not only read in its documentation. */
    public val verified: Boolean,
    public val hasBuzzer: Boolean,
    /** The radio listens between broadcasts, so that commands arrive (SDD §9.8). */
    public val listensBetweenBroadcasts: Boolean,
    public val positionFlags: Set<PositionFlag>,
    public val bluetoothModes: Set<BluetoothMode>,
    public val battery: BatteryProfile? = null,
    /** The tracker ignores position requests that arrive closer than this. `null` if it is unknown. */
    public val minPositionReplySec: Int? = null,
) {
    public companion object {
        /** For unknown models: it promises nothing. */
        public val CONSERVATIVE: HardwareCapabilities =
            HardwareCapabilities(
                hwModel = null,
                verified = false,
                hasBuzzer = false,
                listensBetweenBroadcasts = false,
                positionFlags = emptySet(),
                bluetoothModes = setOf(BluetoothMode.FIXED_PIN),
            )
    }
}

/** Pairing modes of Meshtastic. */
public enum class BluetoothMode {
    /** The node shows a new PIN on its screen each time. */
    RANDOM_PIN,
    FIXED_PIN,
    NO_PIN,
}

public data class BatteryProfile(
    public val capacityMah: Int,
    /** Charge at several voltages without load, from full to empty. */
    public val curve: List<ChargePoint>,
)

public data class ChargePoint(
    public val millivolts: Int,
    public val percent: Int,
)
