package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.repository.Secret

/**
 * The private channel that all the nodes of the user share (RF-PRV-04). Only who has its [key] can see the
 * animals. The [name] is not a secret, but the channels with another one do not hear each other.
 */
public data class GroupChannel(
    public val name: String,
    public val key: Secret,
) {
    /**
     * What each packet says about its channel. It is the same for everybody with the same name and key, and it
     * does not reveal the key.
     */
    public val hash: Int
        get() = (name.encodeToByteArray() + key.reveal()).fold(0) { hash, byte -> hash xor byte.toUByte().toInt() }

    /** As the main channel of a node. */
    public fun asMainChannel(positionPrecisionBits: Int): NodeChannel =
        NodeChannel(name, key, isPublic = false, positionPrecisionBits)

    /** Whether a node already talks in it. */
    public fun isOf(node: NodeChannel): Boolean = name == node.name && key == node.key
}
