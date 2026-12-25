package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.settings.NodeField

/**
 * What has to be the same in all the nodes of the group, so that they hear each other (RF-PRV-09). Only the
 * channel of the [group] says where its nodes are, and it says it whole.
 */
public fun AppSettings.networkOf(group: GroupChannel): NodeConfiguration {
    val isShared = this[Defaults.PRV_NETWORK_MODE] == NetworkMode.SHARED
    return NodeConfiguration(
        radioPreset = this[if (isShared) Defaults.PRV_SHARED_PRESET else Defaults.PRV_ISOLATED_PRESET],
        // A channel with a name of its own moves to another frequency, where the public mesh does not hear it.
        frequencySlot = if (isShared) FrequencySlot.PUBLIC_MESH else FrequencySlot.BY_CHANNEL_NAME,
        mainChannel = group.asMainChannel(this[Defaults.TPL_TRACKER_POSITION_PRECISION_BITS]),
        positionInOtherChannels = false,
    )
}

/** Why a node with this configuration does not hear the [group], or nothing if it does (RF-PRV-05). */
public fun NodeConfiguration.differencesWith(
    group: GroupChannel,
    settings: AppSettings,
): List<NodeChange> =
    changesTo(settings.networkOf(group)).filter { change ->
        when (change.field) {
            NodeField.RADIO_PRESET, NodeField.FREQUENCY_SLOT -> true

            // How much it says of its own place does not matter to the others.
            NodeField.MAIN_CHANNEL -> mainChannel?.let(group::isOf) != true

            else -> false
        }
    }
