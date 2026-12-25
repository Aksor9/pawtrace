package org.pawtrace.core.mesh.protocol

import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import org.meshtastic.proto.ModuleSettings
import org.meshtastic.sdk.AdminBatchScope
import org.meshtastic.sdk.LoRaFrequency
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.repository.Secret

/** The channel that carries what the node says about itself, in the words of the app. */
internal fun mainChannelOf(
    channels: List<Channel>,
    radio: Config.LoRaConfig?,
): NodeChannel? {
    val main = channels.find { it.role == Channel.Role.PRIMARY } ?: return null
    return NodeChannel(
        name = channelNameOf(main, radio),
        key = Secret((main.settings?.psk ?: ByteString.EMPTY).toByteArray()),
        isPublic = main.index in publicChannels(channels),
        positionPrecisionBits = main.precision,
    )
}

/** Without a name of its own, everybody uses that of the preset. */
internal fun channelNameOf(
    channel: Channel,
    radio: Config.LoRaConfig?,
): String {
    val lora = radio ?: Config.LoRaConfig.Builder().build()
    return LoRaFrequency.hashedChannelName(channel.settings?.name.orEmpty(), lora.use_preset, lora.modem_preset)
}

/** Whether another channel in use also says where the node is. */
internal fun hasPositionInOthers(channels: List<Channel>): Boolean =
    channels.any { it.role == Channel.Role.SECONDARY && it.precision > 0 }

/** The channels that are not mentioned in [changes] stay as they are. */
internal suspend fun AdminBatchScope.changeChannels(changes: NodeConfiguration) {
    if (changes.mainChannel == null && changes.positionInOtherChannels == null) return
    val before = listChannels()
    changes.mainChannel?.let { wanted ->
        val main = before.find { it.role == Channel.Role.PRIMARY } ?: Channel.Builder().build()
        setChannel(
            main.with(Channel.Role.PRIMARY) {
                name = wanted.name
                psk = wanted.key.reveal().toByteString()
                // What the group says does not leave the mesh.
                uplink_enabled = false
                downlink_enabled = false
                module_settings = module_settings.withPrecision(wanted.positionPrecisionBits)
            },
        )
    }
    if (changes.positionInOtherChannels == false) {
        before.filter { it.role == Channel.Role.SECONDARY && it.precision > 0 }.forEach { other ->
            setChannel(other.with(Channel.Role.SECONDARY) { module_settings = module_settings.withPrecision(0) })
        }
    }
}

private fun Channel.with(
    role: Channel.Role,
    change: ChannelSettings.Builder.() -> Unit,
): Channel {
    val changed = (settings ?: ChannelSettings.Builder().build()).newBuilder().apply(change).build()
    return newBuilder()
        .also {
            it.role = role
            it.settings = changed
        }.build()
}

private val Channel.precision: Int
    get() = settings?.module_settings?.position_precision ?: 0

private fun ModuleSettings?.withPrecision(bits: Int): ModuleSettings =
    (this ?: ModuleSettings.Builder().build()).newBuilder().apply { position_precision = bits }.build()
