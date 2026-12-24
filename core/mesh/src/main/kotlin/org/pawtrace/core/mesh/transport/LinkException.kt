package org.pawtrace.core.mesh.transport

import org.meshtastic.sdk.MeshtasticException
import org.pawtrace.core.domain.mesh.ConnectionFailure

/** Why a link with a node did not open, or was lost. */
internal enum class LinkFailure(
    /** What the user has to solve. If there is nothing, it is worth trying again. */
    val needsUser: ConnectionFailure? = null,
) {
    BLUETOOTH_OFF(ConnectionFailure.BLUETOOTH_OFF),
    PERMISSION_REVOKED(ConnectionFailure.PERMISSION_REVOKED),

    /** Wrong PIN, or the user closed the request. */
    PAIRING_REJECTED(ConnectionFailure.WRONG_PIN),

    /** The phone keeps a pairing that the node has forgotten. The user has to remove it in the settings. */
    PAIRING_OUTDATED(ConnectionFailure.PAIRING_OUTDATED),

    /** The device does not offer the service of the protocol profile. */
    NOT_A_NODE(ConnectionFailure.NOT_A_GATEWAY),

    /** Even the engine of the SDK refuses to work with it. */
    FIRMWARE_TOO_OLD(ConnectionFailure.FIRMWARE_TOO_OLD),
    UNREACHABLE,
    LOST,

    /** One operation did not finish in the time of the profile. */
    TIMEOUT,

    /** The handshake stopped, or took longer than the profile allows (REV-07). */
    HANDSHAKE_STALLED,
    ;

    val isRecoverable: Boolean
        get() = needsUser == null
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
