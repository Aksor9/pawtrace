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
    val active = channels.filter { it.role != Channel.Role.DISABLED }
    val primaryKey = active.find { it.role == Channel.Role.PRIMARY }.key()
    return active.associate { channel ->
        val lora = radio ?: Config.LoRaConfig.Builder().build()
        val name = LoRaFrequency.hashedChannelName(channel.settings?.name.orEmpty(), lora.use_preset, lora.modem_preset)
        // A secondary channel without a key uses that of the primary one.
        val key = channel.key().takeIf { it.size > 0 } ?: primaryKey
        channel.index to (name.encodeToByteArray().xor() xor key.toByteArray().xor()).toUByte().toInt()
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
