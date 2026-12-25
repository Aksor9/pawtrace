package org.pawtrace.core.domain.hardware

import kotlinx.serialization.Serializable
import org.pawtrace.core.model.PositionFlag

/** What a model of tracker can do, to adapt the template, the commands and the estimates to it. */
@Serializable
public data class HardwareCapabilities(
    /** Version of the format of the JSON file. */
    public val schemaVersion: Int = SCHEMA_VERSION,
    /** Name of the model in Meshtastic, or `null` for [CONSERVATIVE]. */
    public val hwModel: String?,
    /** What the shops call it. */
    public val productName: String? = null,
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
    /** Somebody described this model in the registry. */
    public val isKnown: Boolean get() = hwModel != null

    public companion object {
        public const val SCHEMA_VERSION: Int = 1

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

@Serializable
public data class BatteryProfile(
    public val capacityMah: Int,
    /** Charge at several voltages without load, from full to empty. */
    public val curve: List<ChargePoint>,
    /** What the radio uses while it talks, or `null` if it is unknown. */
    public val transmitMa: Double? = null,
    /** What the GPS uses while it is on, or `null` if it is unknown. */
    public val gpsMa: Double? = null,
) {
    /** How fast something that uses [ma] empties it. */
    public fun pctPerHour(ma: Double): Double = ma / capacityMah * curve.first().percent
}

@Serializable
public data class ChargePoint(
    public val millivolts: Int,
    public val percent: Int,
)
