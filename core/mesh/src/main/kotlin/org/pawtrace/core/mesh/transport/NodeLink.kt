package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * One connection with a node, which carries whole protobuf messages. It is opened once: each attempt uses
 * a new one, so nothing of an earlier attempt can reach the next.
 *
 * Every function throws [LinkException] when the link fails.
 */
internal interface NodeLink {
    /** The phone is asking the user for the PIN. */
    val isPairing: StateFlow<Boolean>

    suspend fun open()

    /** The messages of the node. It has one collector and only ends with a failure. */
    fun messages(): Flow<ByteArray>

    suspend fun send(message: ByteArray)

    /** Wakes up a node that reads a stream of bytes. The other links do not need it. */
    suspend fun wake(bytes: Int) = Unit

    /** Can be called at any moment, also twice or while it opens. */
    suspend fun close()
}
