package org.pawtrace.core.mesh.protocol

import okio.ByteString
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.meshtastic.sdk.LoRaFrequency
import kotlin.experimental.xor

/** The keys that the firmware fills up with zeros when they are shorter. */
private val KEY_SIZES = listOf(16, 32)

/** The public key of the default channel. A key of one byte is a variant of this one, not a secret. */
private val DEFAULT_KEY = "d4f1bb3a20290759f0bcffabcf4e6901".decodeHex()

/**
 * The hash of each channel, by its index. The index only means something to one gateway, while the hash is
 * the same for everybody with the same name and key (SDD §10.2). It can not be turned back into the key.
 */
internal fun channelHashes(
    channels: List<Channel>,
    radio: Config.LoRaConfig?,
): Map<Int, Int> {
    val keys = effectiveKeys(channels)
    return channels.filter { it.index in keys }.associate { channel ->
        val lora = radio ?: Config.LoRaConfig.Builder().build()
        val name = LoRaFrequency.hashedChannelName(channel.settings?.name.orEmpty(), lora.use_preset, lora.modem_preset)
        val key = keys.getValue(channel.index).toByteArray()
        channel.index to (name.encodeToByteArray().xor() xor key.xor()).toUByte().toInt()
    }
}

/** The indexes of those that anyone can read, because their key is not a secret or because they have none. */
internal fun publicChannels(channels: List<Channel>): Set<Int> {
    // Only the last byte of its variants is different.
    val common = DEFAULT_KEY.substring(0, DEFAULT_KEY.size - 1)
    return effectiveKeys(channels)
        .filterValues { it.size == 0 || (it.size == DEFAULT_KEY.size && it.startsWith(common)) }
        .keys
}

/**
 * Of the channels in use, by their index. A secondary channel whose key is not set uses that of the primary
 * one, which is not the same as a key of one zero: that turns off the encryption.
 */
private fun effectiveKeys(channels: List<Channel>): Map<Int, ByteString> {
    val active = channels.filter { it.role != Channel.Role.DISABLED }
    val primary = active.find { it.role == Channel.Role.PRIMARY }
    return active.associate { channel ->
        val isSet = channel.settings?.psk.let { it != null && it.size > 0 }
        channel.index to (if (isSet) channel else primary).key()
    }
}

private fun Channel?.key(): ByteString {
    val key = this?.settings?.psk ?: ByteString.EMPTY
    return when (val variant = key.toByteArray().singleOrNull()?.toInt()) {
        null -> key.filled()
        0 -> ByteString.EMPTY
        else -> defaultKey(variant)
    }
}

private fun defaultKey(variant: Int): ByteString {
    val bytes = DEFAULT_KEY.toByteArray()
    bytes[bytes.lastIndex] = (bytes.last() + variant - 1).toByte()
    return bytes.toByteString()
}

private fun ByteString.filled(): ByteString {
    val size = KEY_SIZES.firstOrNull { size <= it }?.takeIf { size > 0 } ?: size
    return toByteArray().copyOf(size).toByteString()
}

private fun ByteArray.xor(): Byte = fold(0) { hash: Byte, byte -> hash xor byte }
