package org.pawtrace.core.mesh.protocol

import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import org.junit.Test
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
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

    @Test
    fun `short keys are filled up, and a missing one is that of the primary channel`() {
        val short = ByteString.of(1, 2, 3)
        val filled = ByteString.of(1, 2, 3, *ByteArray(13))
        assertEquals(hashOf(channelOf(1, "Pack", filled)), hashOf(channelOf(1, "Pack", short)))
        assertEquals(hashOf(channelOf(1, "Pack", ByteString.of(1))), hashOf(channelOf(1, "Pack", ByteString.EMPTY)))
        // A key of one zero means that there is none.
        assertEquals(hashOf(channelOf(1, "Pack", ByteString.of(1))), hashOf(channelOf(1, "Pack", ByteString.of(0))))
    }

    @Test
    fun `the channels that are not used have no hash`() {
        val unused = channelOf(1, "Pack", ByteString.of(1), Channel.Role.DISABLED)
        assertEquals(setOf(0), channelHashes(listOf(default, unused), radio).keys)
    }
}
