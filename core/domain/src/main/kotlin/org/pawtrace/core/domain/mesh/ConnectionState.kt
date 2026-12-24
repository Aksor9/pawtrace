package org.pawtrace.core.domain.mesh

import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum

/** Connection with the gateway (SDD §11.1). */
public sealed interface ConnectionState {
    public data object Idle : ConnectionState

    public data object Scanning : ConnectionState

    public data class Connecting(
        public val target: GatewayTarget,
    ) : ConnectionState

    /** The gateway asks for its PIN. */
    public data class Bonding(
        public val target: GatewayTarget,
    ) : ConnectionState

    public data class Handshaking(
        public val target: GatewayTarget,
    ) : ConnectionState

    public data class Ready(
        public val target: GatewayTarget,
        public val gateway: GatewayInfo,
    ) : ConnectionState

    /** Connected, but the configuration of the gateway does not allow it to work. */
    public data class Incompatible(
        public val target: GatewayTarget,
        public val gateway: GatewayInfo,
        public val problems: Set<GatewayProblem>,
    ) : ConnectionState

    public data class Reconnecting(
        public val target: GatewayTarget,
        public val attempt: Int,
    ) : ConnectionState

    public data object Disconnecting : ConnectionState

    /** Only for causes that the user must solve. The rest leads to [Reconnecting]. */
    public data class Failed(
        public val cause: ConnectionFailure,
    ) : ConnectionState
}

public enum class ConnectionFailure {
    BLUETOOTH_OFF,
    PERMISSION_REVOKED,
    WRONG_PIN,
}

public enum class GatewayProblem {
    REGION_NOT_SET,
    FIRMWARE_TOO_OLD,
}

/** What the handshake says about the gateway. */
public data class GatewayInfo(
    public val nodeNum: NodeNum,
    public val firmware: String,
    public val hwModel: String? = null,
)
