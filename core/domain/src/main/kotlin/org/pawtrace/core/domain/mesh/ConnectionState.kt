package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RadioSettings

/** Connection with the gateway (SDD §11.1). [ConnectionMachine] is what moves it. */
public sealed interface ConnectionState {
    public data object Idle : ConnectionState

    public data object Scanning : ConnectionState

    /** The app has a gateway to reach, whether it has reached it or not. */
    public sealed interface Active : ConnectionState {
        public val target: GatewayTarget

        /** Attempts that failed since the last time that the connection worked. */
        public val failures: Int
            get() = 0
    }

    public data class Connecting(
        override val target: GatewayTarget,
        override val failures: Int = 0,
    ) : Active

    /** The gateway asks for its PIN. */
    public data class Bonding(
        override val target: GatewayTarget,
        override val failures: Int = 0,
    ) : Active

    public data class Handshaking(
        override val target: GatewayTarget,
        override val failures: Int = 0,
    ) : Active

    public data class Ready(
        override val target: GatewayTarget,
        public val gateway: GatewayInfo,
    ) : Active

    /** Connected, but the configuration of the gateway does not allow it to work. */
    public data class Incompatible(
        override val target: GatewayTarget,
        public val gateway: GatewayInfo,
        public val problems: Set<GatewayProblem>,
    ) : Active

    /**
     * Connected only to configure this node, because the user is doing it now. It does not work as a gateway:
     * nobody else gives it orders or takes its GPS for that of the user (UJ-02).
     */
    public data class SettingUp(
        override val target: GatewayTarget,
        public val gateway: GatewayInfo,
        /** Those that are usual in a node that comes from the shop. */
        public val problems: Set<GatewayProblem> = emptySet(),
    ) : Active

    /** Waiting before the next attempt. */
    public data class Reconnecting(
        override val target: GatewayTarget,
        public val attempt: Int,
    ) : Active {
        override val failures: Int
            get() = attempt
    }

    public data object Disconnecting : ConnectionState

    /** Only for causes that the user must solve. The rest leads to [Reconnecting]. */
    public data class Failed(
        public val cause: ConnectionFailure,
    ) : ConnectionState
}

/** The connected node, if the app can read and change its configuration. It can need it before it works. */
public val ConnectionState.configurable: GatewayInfo?
    get() =
        when (this) {
            is ConnectionState.Ready -> gateway
            is ConnectionState.SettingUp -> gateway.takeUnless { GatewayProblem.FIRMWARE_TOO_OLD in problems }
            is ConnectionState.Incompatible -> gateway.takeUnless { GatewayProblem.FIRMWARE_TOO_OLD in problems }
            else -> null
        }

/** What only the user can solve, with its [error] to explain how. */
public enum class ConnectionFailure(
    public val error: AppError,
) {
    BLUETOOTH_OFF(AppError.BluetoothOff),
    PERMISSION_REVOKED(AppError.BluetoothNotAllowed),
    LOCAL_NETWORK_NOT_ALLOWED(AppError.LocalNetworkNotAllowed),
    WRONG_PIN(AppError.WrongPin),

    /** The phone remembers a pairing that the gateway has forgotten. */
    PAIRING_OUTDATED(AppError.PairingOutdated),
    NOT_A_GATEWAY(AppError.NotAGateway),

    /** So old that the app can not even talk to it. */
    FIRMWARE_TOO_OLD(AppError.FirmwareTooOld),
}

public enum class GatewayProblem(
    public val error: AppError,
) {
    FIRMWARE_TOO_OLD(AppError.FirmwareTooOld),
    REGION_NOT_SET(AppError.RegionNotSet),
    NO_CHANNEL(AppError.NoChannel),
}

/** What the handshake says about the gateway. */
public data class GatewayInfo(
    public val nodeNum: NodeNum,
    public val firmware: String,
    public val hwModel: String? = null,
    /** Whether its positions come from a GPS that moves with whoever carries it, and not from a fixed place. */
    public val hasGps: Boolean = false,
    /** Newer than the last one that passed the tests of the app (REV-20). It can work, so it is only a warning. */
    public val isFirmwareUntested: Boolean = false,
    /** Indexes of its channels whose key is the one that everyone knows, or that have none. */
    public val publicChannels: Set<Int> = emptySet(),
    /** The hashes of all of them. Empty if it does not say them. */
    public val channelHashes: Set<Int> = emptySet(),
    /** `null` if it does not say it. */
    public val radio: RadioSettings? = null,
    /** How others know it. `null` if it has no key yet: the firmware makes it when somebody sets the region. */
    public val contact: NodeContact? = null,
    /** Whether anyone who is near can connect to it. `null` if it does not say it. */
    public val bluetooth: BluetoothState? = null,
)
