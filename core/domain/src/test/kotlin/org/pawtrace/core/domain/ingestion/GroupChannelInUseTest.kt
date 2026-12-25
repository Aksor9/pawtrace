package org.pawtrace.core.domain.ingestion

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemorySecretStore
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupChannelInUseTest {
    private val channels = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
    private val mesh = FakeMeshGateway()
    private val inUse = GroupChannelInUse(channels, mesh)

    private fun hears(vararg hashes: Int) {
        val gateway = GatewayInfo(Samples.NODE, "2.7.0", channelHashes = hashes.toSet())
        mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), gateway)
    }

    /** The collars still have the old channel, and their positions can not disappear from the map. */
    @Test
    fun `a new channel does not count until the gateway has it`() =
        runTest {
            assertNull(inUse.hash(), "Not connected")
            hears(8)
            assertNull(inUse.hash(), "The group has no channel")
            val hash = checkNotNull(channels.create("Animals").getOrNull()).hash
            hears((hash + 1) % 256)
            assertNull(inUse.hash(), "The node does not have it yet")
            hears(8, hash)
            assertEquals(hash, inUse.hash())
        }
}
