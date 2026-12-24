package org.pawtrace.core.mesh.transport

import org.meshtastic.sdk.MeshtasticException

/** Why a link with a node did not open, or was lost. The ones that are not recoverable need the user. */
internal enum class LinkFailure(
    val isRecoverable: Boolean,
) {
    BLUETOOTH_OFF(isRecoverable = false),
    PERMISSION_REVOKED(isRecoverable = false),

    /** Wrong PIN, or the user closed the request. */
    PAIRING_REJECTED(isRecoverable = false),

    /** The phone keeps a pairing that the node has forgotten. The user has to remove it in the settings. */
    PAIRING_OUTDATED(isRecoverable = false),

    /** The device does not offer the service of the protocol profile. */
    NOT_A_NODE(isRecoverable = false),

    /** Even the engine of the SDK refuses to work with it. */
    FIRMWARE_TOO_OLD(isRecoverable = false),
    UNREACHABLE(isRecoverable = true),
    LOST(isRecoverable = true),

    /** One operation did not finish in the time of the profile. */
    TIMEOUT(isRecoverable = true),

    /** The handshake stopped, or took longer than the profile allows (REV-07). */
    HANDSHAKE_STALLED(isRecoverable = true),
}

/** [status] is the code of the Bluetooth stack, for diagnostics. The message never says which node it is. */
internal class LinkException(
    val failure: LinkFailure,
    val status: Int? = null,
    cause: Throwable? = null,
) : MeshtasticException.Transport(
        reason = failure.name + status?.let { " (status $it)" }.orEmpty(),
        cause = cause,
    )
