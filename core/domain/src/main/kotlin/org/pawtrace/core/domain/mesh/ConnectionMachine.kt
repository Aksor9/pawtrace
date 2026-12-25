package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionState.Active
import org.pawtrace.core.domain.mesh.ConnectionState.Bonding
import org.pawtrace.core.domain.mesh.ConnectionState.Connecting
import org.pawtrace.core.domain.mesh.ConnectionState.Disconnecting
import org.pawtrace.core.domain.mesh.ConnectionState.Failed
import org.pawtrace.core.domain.mesh.ConnectionState.Handshaking
import org.pawtrace.core.domain.mesh.ConnectionState.Idle
import org.pawtrace.core.domain.mesh.ConnectionState.Incompatible
import org.pawtrace.core.domain.mesh.ConnectionState.Ready
import org.pawtrace.core.domain.mesh.ConnectionState.Reconnecting
import org.pawtrace.core.domain.mesh.ConnectionState.Scanning
import org.pawtrace.core.domain.mesh.ConnectionState.SettingUp
import org.pawtrace.core.model.GatewayTarget

/** What moves the connection: the user, the gateway and the phone (SDD §11.1). */
public sealed interface ConnectionInput {
    /** The user looks for gateways. */
    public data object Search : ConnectionInput

    /** Because of the time or of the user. */
    public data object SearchEnded : ConnectionInput

    public data class Connect(
        public val target: GatewayTarget,
    ) : ConnectionInput

    public data object PinRequested : ConnectionInput

    public data object Paired : ConnectionInput

    /** The gateway can be talked to, but it has not said who it is. */
    public data object LinkOpened : ConnectionInput

    public data class HandshakeDone(
        public val gateway: GatewayInfo,
        public val problems: Set<GatewayProblem> = emptySet(),
        /** The user only wants to configure this node. */
        public val isForSetup: Boolean = false,
    ) : ConnectionInput

    /** The gateway has the configuration that it needed. */
    public data object Corrected : ConnectionInput

    /** Anything that can solve itself: out of range, a restart of the gateway, a timeout. */
    public data object LinkLost : ConnectionInput

    /** Something that only the user can solve. */
    public data class Blocked(
        public val cause: ConnectionFailure,
    ) : ConnectionInput

    public data object Solved : ConnectionInput

    /** It is time for the next attempt. */
    public data object WaitElapsed : ConnectionInput

    /** The user, or the app in the background, does not want the connection any more. */
    public data object Disconnect : ConnectionInput

    /** The link is closed. */
    public data object Disconnected : ConnectionInput
}

/** Keeps the state of the connection. An input that makes no sense in a state is ignored, and logged. */
public class ConnectionMachine(
    private val logger: Logger,
) {
    private val mutableState = MutableStateFlow<ConnectionState>(Idle)

    public val state: StateFlow<ConnectionState> = mutableState.asStateFlow()

    public fun on(input: ConnectionInput) {
        do {
            val before = mutableState.value
            val after = before.after(input)
            // Only the names: the target says where the gateway of the user is.
            if (after == null) logger.log(LogLevel.DEBUG, "connection", "Ignored ${input.name} in ${before.name}")
        } while (after != null && !mutableState.compareAndSet(before, after))
    }

    private val Any.name get() = this::class.simpleName
}

/** The next state, or null if [input] makes no sense in this one. */
internal fun ConnectionState.after(input: ConnectionInput): ConnectionState? =
    when (this) {
        Idle, Scanning -> atRest(input)
        Disconnecting -> Idle.takeIf { input == ConnectionInput.Disconnected }
        is Failed -> Idle.takeIf { input == ConnectionInput.Solved || input == ConnectionInput.Disconnect }
        is Active -> active(input)
    }

private fun ConnectionState.atRest(input: ConnectionInput): ConnectionState? =
    when (input) {
        ConnectionInput.Search -> Scanning.takeIf { this == Idle }
        ConnectionInput.SearchEnded, ConnectionInput.Disconnect -> Idle.takeIf { this == Scanning }
        is ConnectionInput.Connect -> Connecting(input.target)
        is ConnectionInput.Blocked -> Failed(input.cause)
        else -> null
    }

private fun Active.active(input: ConnectionInput): ConnectionState? =
    when (input) {
        ConnectionInput.LinkLost -> Reconnecting(target, failures + 1).takeIf { this !is Reconnecting }
        ConnectionInput.Disconnect -> if (this is Reconnecting || this is Incompatible) Idle else Disconnecting
        is ConnectionInput.Blocked -> Failed(input.cause)
        else -> forward(input)
    }

private fun Active.forward(input: ConnectionInput): ConnectionState? =
    when (this) {
        is Connecting -> {
            when (input) {
                ConnectionInput.PinRequested -> Bonding(target, failures)
                ConnectionInput.LinkOpened -> Handshaking(target, failures)
                else -> null
            }
        }

        is Bonding -> {
            Connecting(target, failures).takeIf { input == ConnectionInput.Paired }
        }

        is Handshaking -> {
            (input as? ConnectionInput.HandshakeDone)?.let { finished(it) }
        }

        is Incompatible -> {
            Handshaking(target).takeIf { input == ConnectionInput.Corrected }
        }

        is Reconnecting -> {
            Connecting(target, failures).takeIf { input == ConnectionInput.WaitElapsed }
        }

        is Ready, is SettingUp -> {
            null
        }
    }

private fun Handshaking.finished(handshake: ConnectionInput.HandshakeDone): Active =
    when {
        handshake.isForSetup -> SettingUp(target, handshake.gateway, handshake.problems)
        handshake.problems.isEmpty() -> Ready(target, handshake.gateway)
        else -> Incompatible(target, handshake.gateway, handshake.problems)
    }
