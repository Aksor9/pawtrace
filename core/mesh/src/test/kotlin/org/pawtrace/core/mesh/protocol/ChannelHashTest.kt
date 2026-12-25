package org.pawtrace.core.mesh.protocol

import okio.ByteString
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import org.junit.Test
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ChannelHashTest {
    private val radio =
        Config.LoRaConfig
            .Builder()
            .apply { use_preset = true }
            .build()
    private val default = channelOf(0, "", ByteString.of(1), Channel.Role.PRIMARY)

    private fun hashOf(channel: Channel) = channelHashes(listOf(default, channel), radio)[channel.index]

    @Test
    fun `the default channel has its known hash`() {
        // The one that every node shows for the channel LongFast.
        assertEquals(mapOf(0 to 8), channelHashes(listOf(default), radio))
    }

    @Test
    fun `it is the same in another position, and different with another name or key`() {
        val key = "this is a key of the tests only!".encodeUtf8()
        val pack = hashOf(channelOf(1, "Pack", key))
        assertEquals(pack, hashOf(channelOf(4, "Pack", key)))
        assertNotEquals(pack, hashOf(channelOf(1, "Herd", key)))
        assertNotEquals(pack, hashOf(channelOf(1, "Pack", "this is another key of the tests".encodeUtf8())))
    }

    /** The app makes it by itself for the packages of a group. */
    @Test
    fun `it is that of the channel of a group`() {
        val key = "this is a key of the tests only!".encodeUtf8()
        assertEquals(GroupChannel("Pack", Secret(key.toByteArray())).hash, hashOf(channelOf(1, "Pack", key)))
    }

    @Test
    fun `short keys are filled up, and a missing one is that of the primary channel`() {
        val short = ByteString.of(1, 2, 3)
        val filled = ByteString.of(1, 2, 3, *ByteArray(13))
        assertEquals(hashOf(channelOf(1, "Pack", filled)), hashOf(channelOf(1, "Pack", short)))
        assertEquals(hashOf(channelOf(1, "Pack", ByteString.of(1))), hashOf(channelOf(1, "Pack", ByteString.EMPTY)))
    }

    @Test
    fun `a key of one zero turns off the encryption, so only the name counts`() {
        val open = channelOf(0, "Pack", ByteString.of(0), Channel.Role.PRIMARY)
        assertEquals('P'.code xor 'a'.code xor 'c'.code xor 'k'.code, hashOf(channelOf(1, "Pack", ByteString.of(0))))
        assertEquals(hashOf(channelOf(1, "Pack", ByteString.of(0))), channelHashes(listOf(open), radio)[0])
    }

    @Test
    fun `everyone can read a channel with a key of the firmware or without one`() {
        val key = "this is a key of the tests only!".encodeUtf8()
        val written = "d4f1bb3a20290759f0bcffabcf4e6901".decodeHex()
        val pack = channelOf(0, "Pack", key, Channel.Role.PRIMARY)
        val others =
            listOf(
                channelOf(1, "Herd", ByteString.of(1)),
                channelOf(2, "Herd", ByteString.of(7)),
                channelOf(3, "Herd", ByteString.of(0)),
                channelOf(4, "Herd", written),
                // It uses the key of the first one.
                channelOf(5, "Herd", ByteString.EMPTY),
                channelOf(6, "", ByteString.of(1), Channel.Role.DISABLED),
            )
        assertEquals(setOf(1, 2, 3, 4), publicChannels(listOf(pack) + others))
        assertEquals(setOf(0, 1, 2, 3, 4, 5), publicChannels(listOf(default) + others))
        assertEquals(emptySet(), publicChannels(emptyList()))
    }

    @Test
    fun `the channels that are not used have no hash`() {
        val unused = channelOf(1, "Pack", ByteString.of(1), Channel.Role.DISABLED)
        assertEquals(setOf(0), channelHashes(listOf(default, unused), radio).keys)
    }
}
