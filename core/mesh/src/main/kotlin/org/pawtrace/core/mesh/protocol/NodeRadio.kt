package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.LoRaConfig
import org.meshtastic.proto.Config.LoRaConfig.ModemPreset
import org.meshtastic.proto.Config.LoRaConfig.RegionCode
import org.meshtastic.sdk.AdminBatchScope
import org.meshtastic.sdk.LoRaFrequency
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.RadioPreset

internal fun LoRaConfig.regionName(): String? = region.takeIf { it != RegionCode.UNSET }?.name

internal fun regionOrNull(name: String): RegionCode? = RegionCode.entries.find { it.name == name }

internal fun LoRaConfig.radioPreset(): RadioPreset? =
    modem_preset.takeIf { use_preset }?.let { preset -> RadioPreset.entries.find { it.name == preset.name } }

internal fun LoRaConfig.frequencySlot(): FrequencySlot =
    when {
        override_frequency != 0f -> FrequencySlot.OTHER
        channel_num == 0 -> FrequencySlot.BY_CHANNEL_NAME
        channel_num == publicSlot() -> FrequencySlot.PUBLIC_MESH
        else -> FrequencySlot.OTHER
    }

/** Where the nodes with the same radio talk if their main channel is that of the shop. */
private fun LoRaConfig.publicSlot(): Int {
    val fromTheShop =
        newBuilder()
            .apply {
                use_preset = true
                channel_num = 0
                override_frequency = 0f
            }.build()
    return LoRaFrequency.plan(fromTheShop, primaryChannelName = "").slot ?: 0
}

/**
 * How the app would set up a group that talks in the [chosen] channel, so that it hears the nodes with this
 * radio. `null` if none of its ways ends in the same frequency.
 */
internal fun networkModeOf(
    radio: LoRaConfig,
    main: Channel,
    chosen: Channel,
): NetworkMode? {
    if (radio.regionName() == null || radio.override_frequency != 0f) return null
    val slot = LoRaFrequency.plan(radio, channelNameOf(main, radio)).slot
    val byName = radio.newBuilder().apply { channel_num = 0 }.build()
    return when (slot) {
        null -> null
        radio.publicSlot() -> NetworkMode.SHARED
        LoRaFrequency.plan(byName, channelNameOf(chosen, radio)).slot -> NetworkMode.ISOLATED
        else -> null
    }
}

/** Everything at once: the slot depends on the region and on the preset. */
internal suspend fun AdminBatchScope.changeRadio(changes: NodeConfiguration) {
    if (with(changes) { region == null && radioPreset == null && frequencySlot == null }) return
    val before = getConfig(ConfigType.LORA_CONFIG).lora ?: LoRaConfig.Builder().build()
    val after = before.newBuilder()
    changes.region?.let(::regionOrNull)?.let { after.region = it }
    changes.radioPreset?.let {
        after.use_preset = true
        after.modem_preset = ModemPreset.valueOf(it.name)
    }
    when (changes.frequencySlot) {
        FrequencySlot.PUBLIC_MESH -> after.talkIn(after.build().publicSlot())
        FrequencySlot.BY_CHANNEL_NAME -> after.talkIn(slot = 0)
        FrequencySlot.OTHER, null -> Unit
    }
    setConfig(Config.Builder().apply { lora = after.build() }.build())
}

private fun LoRaConfig.Builder.talkIn(slot: Int) {
    channel_num = slot
    override_frequency = 0f
}
