package org.pawtrace.core.domain.mesh

import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset

/**
 * The part of the configuration of a Meshtastic node that the app reads or changes. In the intervals, 0 is
 * the default of the firmware, and [Int.MAX_VALUE] is never.
 */
public data class NodeConfiguration(
    /** Name of the LoRa region, for example `EU_868`. `null` if it is not set. */
    public val region: String? = null,
    /** `null` also if somebody chose each parameter of the radio. */
    public val radioPreset: RadioPreset? = null,
    public val frequencySlot: FrequencySlot? = null,
    /** The one that carries the positions, and what the node says about itself. */
    public val mainChannel: NodeChannel? = null,
    /** Whether the other channels of the node also say where it is. */
    public val positionInOtherChannels: Boolean? = null,
    public val name: NodeName? = null,
    /** The keys of the nodes that can give it orders (RF-PRV-03). */
    public val administrators: Set<PublicKey>? = null,
    /** `null` if this version of the app does not know the role. */
    public val role: NodeRole? = null,
    public val positionBroadcastSec: Int? = null,
    public val gpsUpdateSec: Int? = null,
    public val smartBroadcast: Boolean? = null,
    public val positionFlags: Set<PositionFlag>? = null,
    public val deviceTelemetrySec: Int? = null,
    public val externalNotificationBell: Boolean? = null,
    /** Who can connect to it by Bluetooth (RF-PRV-08). */
    public val bluetooth: BluetoothAccess? = null,
) {
    /** `null` if it does not say both. */
    public val intervals: TrackerIntervals?
        get() = positionBroadcastSec?.let { position -> gpsUpdateSec?.let { TrackerIntervals(position, it) } }

    /** What it is after [changes]. */
    public fun updatedWith(changes: NodeConfiguration): NodeConfiguration =
        withNetworkOf(changes).copy(
            name = changes.name ?: name,
            administrators = changes.administrators ?: administrators,
            role = changes.role ?: role,
            positionBroadcastSec = changes.positionBroadcastSec ?: positionBroadcastSec,
            gpsUpdateSec = changes.gpsUpdateSec ?: gpsUpdateSec,
            smartBroadcast = changes.smartBroadcast ?: smartBroadcast,
            positionFlags = changes.positionFlags ?: positionFlags,
            deviceTelemetrySec = changes.deviceTelemetrySec ?: deviceTelemetrySec,
            externalNotificationBell = changes.externalNotificationBell ?: externalNotificationBell,
            bluetooth = changes.bluetooth ?: bluetooth,
        )

    private fun withNetworkOf(changes: NodeConfiguration) =
        copy(
            region = changes.region ?: region,
            radioPreset = changes.radioPreset ?: radioPreset,
            frequencySlot = changes.frequencySlot ?: frequencySlot,
            mainChannel = changes.mainChannel ?: mainChannel,
            positionInOtherChannels = changes.positionInOtherChannels ?: positionInOtherChannels,
        )
}

/** Changes to a node. A `null` field of [values] stays as it is. */
public data class ConfigChangeSet(
    public val values: NodeConfiguration,
) {
    init {
        require(values != NodeConfiguration()) { "Nothing to change" }
    }
}

/** Which node a configuration change is for. */
public sealed interface AdminTarget {
    /** The connected gateway. */
    public data object Local : AdminTarget

    /** A node reached through the mesh, which must trust the key of the gateway. */
    public data class Remote(
        public val node: NodeNum,
    ) : AdminTarget
}
