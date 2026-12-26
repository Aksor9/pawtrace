package org.pawtrace.core.designsystem.component

import org.pawtrace.core.domain.mesh.NodePin

/** What the app says to whoever asks for the PIN of a node. */
sealed interface PinAnswer {
    /** Only for the owner of the phone. */
    data class Known(
        val pin: NodePin,
    ) : PinAnswer

    data object Unknown : PinAnswer

    /** Without a lock in the phone, the app can not know who asks for it. */
    data object NoLock : PinAnswer
}
