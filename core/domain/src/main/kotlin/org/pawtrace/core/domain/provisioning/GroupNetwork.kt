package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.model.RadioPreset

/**
 * What has to be the same in all the nodes of the group, so that they hear each other (RF-PRV-09). Only the
 * channel of the [group] says where its nodes are, and it says it whole.
 */
public fun AppSettings.networkOf(group: GroupChannel): NodeConfiguration {
    val mode = this[Defaults.PRV_NETWORK_MODE]
    return NodeConfiguration(
        radioPreset = this[mode.preset],
        // A channel with a name of its own moves to another frequency, where the public mesh does not hear it.
        frequencySlot = if (mode == NetworkMode.SHARED) FrequencySlot.PUBLIC_MESH else FrequencySlot.BY_CHANNEL_NAME,
        mainChannel = group.asMainChannel(this[Defaults.TPL_TRACKER_POSITION_PRECISION_BITS]),
        positionInOtherChannels = false,
    )
}

/** The setting with the radio of each mode. */
public val NetworkMode.preset: ChoiceSetting<RadioPreset>
    get() =
        when (this) {
            NetworkMode.SHARED -> Defaults.PRV_SHARED_PRESET
            NetworkMode.ISOLATED -> Defaults.PRV_ISOLATED_PRESET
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
