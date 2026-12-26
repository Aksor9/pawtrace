package org.pawtrace.core.mesh.transport

import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.mesh.NodePins
import java.util.concurrent.ConcurrentHashMap

/** The PIN of one node, for when Android asks for it. */
internal interface PairingKey {
    /** `null` if the user has to write it. */
    suspend fun pin(): NodePin?

    /** It was not right, for example because somebody reset the node. */
    fun reject()
}

internal object NoPairingKey : PairingKey {
    override suspend fun pin(): NodePin? = null

    override fun reject() = Unit
}

/** Those that the app knows. After a wrong one it is the turn of the user, or the app would insist with it forever. */
internal class PairingKeys(
    private val pins: NodePins,
) {
    private val rejected = ConcurrentHashMap<String, NodePin>()

    fun of(address: String): PairingKey =
        object : PairingKey {
            private var given: NodePin? = null

            override suspend fun pin(): NodePin? =
                pins.at(address)?.takeIf { it != rejected[address] }.also {
                    given =
                        it
                }

            override fun reject() {
                given?.let { rejected[address] = it }
            }
        }
}
