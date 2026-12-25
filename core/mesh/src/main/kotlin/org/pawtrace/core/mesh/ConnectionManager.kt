package org.pawtrace.core.mesh

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.TransportState
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionInput
import org.pawtrace.core.domain.mesh.ConnectionMachine
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.reconnectDelay
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.mesh.protocol.Handshake
import org.pawtrace.core.mesh.protocol.MeshSession
import org.pawtrace.core.mesh.transport.LinkException
import org.pawtrace.core.mesh.transport.LinkFailure
import org.pawtrace.core.mesh.transport.PhoneConditions
import org.pawtrace.core.model.GatewayTarget

/**
 * Keeps the connection with a gateway until somebody ends it (SDD §11.1). What it does and what the user
 * sees can not disagree: everything that happens goes through the [ConnectionMachine].
 *
 * There is no limit of attempts. Who does not want them in the background disconnects.
 */
internal class ConnectionManager(
    private val scope: CoroutineScope,
    private val phone: PhoneConditions,
    private val settings: SettingsRepository,
    private val logger: Logger,
    private val onEvent: suspend (MeshEvent) -> Unit,
) {
    private val machine = ConnectionMachine(logger)

    /** Held while a connection starts or ends. */
    private val turn = Mutex()
    private var connection: Job? = null

    /** The one that can send now. */
    @Volatile
    var client: RadioClient? = null
        private set

    val state: StateFlow<ConnectionState> = machine.state

    /**
     * Returns how the first attempt ended. If it can still work, it keeps trying.
     *
     * @param isForSetup the user only wants to configure this node.
     * @param open the session of each attempt.
     */
    suspend fun connect(
        target: GatewayTarget,
        isForSetup: Boolean = false,
        open: () -> MeshSession,
    ): AppResult<GatewayInfo> {
        val first = CompletableDeferred<AppResult<GatewayInfo>>()
        turn.withLock {
            close()
            val starting = scope.launch { stayConnected(Wanted(target, isForSetup, open), first) }
            starting.invokeOnCompletion { first.complete(AppResult.Err(AppError.NotConnected)) }
            connection = starting
        }
        return first.await()
    }

    suspend fun disconnect(): Unit = turn.withLock { close() }

    /** While there is a connection, it is more important than the search. */
    fun showSearch(isRunning: Boolean) =
        machine.on(if (isRunning) ConnectionInput.Search else ConnectionInput.SearchEnded)

    private suspend fun close() {
        if (state.value != ConnectionState.Idle) machine.on(ConnectionInput.Disconnect)
        connection?.cancelAndJoin()
        connection = null
        // It could still move until it was cancelled.
        if (state.value !in ENDED) machine.on(ConnectionInput.Disconnect)
        if (state.value == ConnectionState.Disconnecting) machine.on(ConnectionInput.Disconnected)
    }

    private suspend fun stayConnected(
        wanted: Wanted,
        first: CompletableDeferred<AppResult<GatewayInfo>>,
    ) {
        while (true) {
            val cause = phone.blocker(wanted.target).first() ?: connectUntilBlocked(wanted, first)
            machine.on(ConnectionInput.Blocked(cause))
            first.complete(AppResult.Err(cause.error))
            // The phone says when these are solved. For the rest, the user has to connect again.
            if (cause !in OF_THE_PHONE) return
            phone.blocker(wanted.target).first { it == null }
            machine.on(ConnectionInput.Solved)
        }
    }

    private suspend fun connectUntilBlocked(
        wanted: Wanted,
        first: CompletableDeferred<AppResult<GatewayInfo>>,
    ): ConnectionFailure =
        coroutineScope {
            val attempts = async { keepTrying(wanted, first) }
            val blocker = async { phone.blocker(wanted.target).filterNotNull().first() }
            val cause =
                select {
                    attempts.onAwait { it }
                    blocker.onAwait { it }
                }
            coroutineContext.cancelChildren()
            cause
        }

    /** Until there is something that only the user can solve. */
    private suspend fun keepTrying(
        wanted: Wanted,
        first: CompletableDeferred<AppResult<GatewayInfo>>,
    ): ConnectionFailure {
        machine.on(ConnectionInput.Connect(wanted.target))
        while (true) {
            val failure = attempt(wanted.open(), wanted.isForSetup, first)
            failure.needsUser?.let { return it }
            machine.on(ConnectionInput.LinkLost)
            first.complete(AppResult.Err(failure.error))
            val failures = (state.value as? ConnectionState.Active)?.failures ?: 1
            delay(settings.settings.first().reconnectDelay(failures))
            machine.on(ConnectionInput.WaitElapsed)
        }
    }

    /** One connection, until it ends. */
    private suspend fun attempt(
        session: MeshSession,
        isForSetup: Boolean,
        first: CompletableDeferred<AppResult<GatewayInfo>>,
    ): LinkFailure =
        coroutineScope {
            val progress = launch(start = CoroutineStart.UNDISPATCHED) { session.linkState.collect(::show) }
            try {
                session.run(onEvent) { handshake, sender ->
                    // Both could come at the same time.
                    show(TransportState.Connected)
                    client = sender
                    machine.on(ConnectionInput.HandshakeDone(handshake.gateway, handshake.problems, isForSetup))
                    first.complete(handshake.result(isForSetup))
                }
            } catch (e: LinkException) {
                logger.log(LogLevel.INFO, "connection", "Ended: ${e.message}")
                e.failure
            } finally {
                client = null
                progress.cancel()
            }
        }

    /** Some states of the link can be too short to be seen. */
    private fun show(link: TransportState) {
        when (link) {
            TransportState.Bonding -> {
                machine.on(ConnectionInput.PinRequested)
            }

            TransportState.Connecting, TransportState.Connected -> {
                if (state.value is ConnectionState.Bonding) machine.on(ConnectionInput.Paired)
                val isOpen = link == TransportState.Connected
                if (isOpen && state.value is ConnectionState.Connecting) machine.on(ConnectionInput.LinkOpened)
            }

            else -> {
                // The session says why it ends.
            }
        }
    }

    /** What a node lacks from the shop is no problem for who comes to configure it. */
    private fun Handshake.result(isForSetup: Boolean): AppResult<GatewayInfo> {
        val serious = if (isForSetup) problems.intersect(setOf(GatewayProblem.FIRMWARE_TOO_OLD)) else problems
        return serious.minOrNull()?.let { AppResult.Err(it.error) } ?: AppResult.Ok(gateway)
    }

    private class Wanted(
        val target: GatewayTarget,
        val isForSetup: Boolean,
        val open: () -> MeshSession,
    )

    private companion object {
        val ENDED = setOf(ConnectionState.Idle, ConnectionState.Disconnecting)
        val OF_THE_PHONE =
            setOf(
                ConnectionFailure.BLUETOOTH_OFF,
                ConnectionFailure.PERMISSION_REVOKED,
                ConnectionFailure.LOCAL_NETWORK_NOT_ALLOWED,
            )
    }
}

private val LinkFailure.error: AppError
    get() = if (this == LinkFailure.HANDSHAKE_STALLED) AppError.Timeout("handshake") else AppError.GatewayUnreachable
