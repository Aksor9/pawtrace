package org.pawtrace.core.mesh

import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSet
import org.meshtastic.proto.Config
import org.meshtastic.sdk.ChannelUrl
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.sharing.ChannelLinks
import org.pawtrace.core.domain.sharing.GroupPackage
import org.pawtrace.core.mesh.protocol.channelNameOf
import org.pawtrace.core.mesh.protocol.networkModeOf
import org.pawtrace.core.mesh.protocol.publicChannels
import org.pawtrace.core.mesh.protocol.radioPreset

/**
 * The links with which the official apps share their channels, for a group that starts to use this one. The
 * first private channel is that of the group, because in a public one there is nothing to protect.
 */
public class MeshtasticChannelLinks : ChannelLinks {
    override fun read(text: String): AppResult<GroupPackage>? {
        if (!LINK.containsMatchIn(text.trim())) return null
        val set = ChannelUrl.parse(text)?.takeIf { it.settings.isNotEmpty() }
        return if (set == null) AppResult.Err(AppError.DocumentUnreadable) else packageOf(set)
    }

    private fun packageOf(set: ChannelSet): AppResult<GroupPackage> {
        val channels = set.channels()
        val public = publicChannels(channels)
        val chosen = channels.find { it.index !in public }
        val group = chosen?.let { groupOf(it, main = channels.first(), set.lora_config) }
        return when {
            chosen == null -> AppResult.Err(AppError.PublicChannel)
            group == null -> AppResult.Err(AppError.ChannelLinkUnsupported)
            else -> AppResult.Ok(group)
        }
    }

    /** `null` with a radio that the app can not write in the nodes. */
    private fun groupOf(
        chosen: Channel,
        main: Channel,
        radio: Config.LoRaConfig?,
    ): GroupPackage? {
        val preset = radio?.radioPreset()
        val mode = radio?.let { networkModeOf(it, main, chosen) }
        // The hash and the encryption of these are other ones.
        val isNewKind = chosen.settings?.use_aead == true
        if (preset == null || mode == null || isNewKind) return null
        val key = Secret(chosen.settings?.psk?.toByteArray() ?: ByteArray(0))
        return GroupPackage(GroupChannel(channelNameOf(chosen, radio), key), mode, preset)
    }

    private fun ChannelSet.channels(): List<Channel> =
        settings.mapIndexed { position, one ->
            Channel
                .Builder()
                .apply {
                    index = position
                    settings = one
                    role = if (position == 0) Channel.Role.PRIMARY else Channel.Role.SECONDARY
                }.build()
        }

    private companion object {
        val LINK = Regex("""^https?://(www\.)?meshtastic\.org/e/""", RegexOption.IGNORE_CASE)
    }
}
