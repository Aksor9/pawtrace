package org.pawtrace.core.domain.mesh

import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag

/**
 * The part of the configuration of a Meshtastic node that the app reads or changes. In the intervals, 0 is
 * the default of the firmware, and [Int.MAX_VALUE] is never.
 */
public data class NodeConfiguration(
    /** Name of the LoRa region, for example `EU_868`. `null` if it is not set. */
    public val region: String? = null,
    /** The one that carries the positions, and what the node says about itself. */
    public val mainChannel: NodeChannel? = null,
    /** Whether the other channels of the node also say where it is. */
    public val positionInOtherChannels: Boolean? = null,
    /** `null` if this version of the app does not know the role. */
    public val role: NodeRole? = null,
    public val positionBroadcastSec: Int? = null,
    public val gpsUpdateSec: Int? = null,
    public val smartBroadcast: Boolean? = null,
    public val positionFlags: Set<PositionFlag>? = null,
    public val deviceTelemetrySec: Int? = null,
    public val externalNotificationBell: Boolean? = null,
) {
    /** What it is after [changes]. */
    public fun updatedWith(changes: NodeConfiguration): NodeConfiguration =
        NodeConfiguration(
            region = changes.region ?: region,
            mainChannel = changes.mainChannel ?: mainChannel,
            positionInOtherChannels = changes.positionInOtherChannels ?: positionInOtherChannels,
            role = changes.role ?: role,
            positionBroadcastSec = changes.positionBroadcastSec ?: positionBroadcastSec,
            gpsUpdateSec = changes.gpsUpdateSec ?: gpsUpdateSec,
            smartBroadcast = changes.smartBroadcast ?: smartBroadcast,
            positionFlags = changes.positionFlags ?: positionFlags,
            deviceTelemetrySec = changes.deviceTelemetrySec ?: deviceTelemetrySec,
            externalNotificationBell = changes.externalNotificationBell ?: externalNotificationBell,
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
