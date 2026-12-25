package org.pawtrace.core.domain.ingestion

import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.provisioning.GroupChannels

/**
 * The private channel of the group, from when the gateway has it (REV-16). Until then the collars still talk in
 * another one, and the map must not lose them because the user has created a channel.
 */
public class GroupChannelInUse(
    private val channels: GroupChannels,
    private val mesh: MeshGateway,
) : GroupChannel {
    override suspend fun hash(): Int? {
        val gateway = (mesh.connectionState.value as? ConnectionState.Ready)?.gateway
        val heard = gateway?.channelHashes.orEmpty()
        // Reading a secret takes a while, and this happens with each position.
        if (heard.isEmpty()) return null
        return channels
            .read()
            .getOrNull()
            ?.hash
            ?.takeIf(heard::contains)
    }
}
