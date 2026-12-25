package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * A gateway that plays a [Scenario] in real time, or faster (RF-SIM-01).
 *
 * @param scope where the simulation runs between a connection and its end.
 * @param clock must move together with the delays of [scope].
 */
public class SimulatedMeshGateway(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val scenarios: ScenarioReader = ScenarioReader(),
) : MeshGateway {
    private val state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    private val received = MutableSharedFlow<MeshEvent>()

    /** Held while the connection starts or ends. */
    private val connecting = Mutex()

    @Volatile
    private var session: Session? = null
    private var player: Job? = null

    private val ready: Session? get() = session.takeIf { state.value is ConnectionState.Ready }

    override val connectionState: StateFlow<ConnectionState> = state.asStateFlow()

    override val events: Flow<MeshEvent> = received.asSharedFlow()

    /** The demo is already connected, and there is nothing else to find. */
    override fun search(profile: ProtocolProfile): Flow<AppResult<List<NearbyGateway>>> =
        flowOf(AppResult.Ok(emptyList()))

    override suspend fun connect(
        target: GatewayTarget,
        profile: ProtocolProfile,
    ): AppResult<GatewayInfo> =
        connecting.withLock {
            close()
            if (target is GatewayTarget.Simulated) {
                scenarios.find(target.scenarioId).map { open(target, it) }
            } else {
                AppResult.Err(AppError.InvalidInput("target"))
            }
        }

    override suspend fun disconnect(): Unit = connecting.withLock { close() }

    override suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle> =
        ready.use { AppResult.Ok(command(node, Orders::requestPosition)) }

    override suspend fun sendText(
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle> = ready.use { AppResult.Ok(command(node, Orders::sendText)) }

    override suspend fun readIntervals(node: NodeNum): AppResult<CommandHandle> =
        ready.use { AppResult.Ok(command(node, Orders::readIntervals)) }

    override suspend fun changeIntervals(
        node: NodeNum,
        intervals: TrackerIntervals,
    ): AppResult<CommandHandle> =
        ready.use { AppResult.Ok(command(node) { command, at -> changeIntervals(command, intervals, at) }) }

    override suspend fun readLocalConfig(): AppResult<NodeConfiguration> = ready.use { AppResult.Ok(readConfig()) }

    /** In a remote node, only a change of its intervals has an effect. */
    override suspend fun writeConfig(
        target: AdminTarget,
        changes: ConfigChangeSet,
    ): AppResult<Unit> =
        ready.use {
            when (target) {
                AdminTarget.Local -> {
                    AppResult.Ok(writeConfig(changes.values))
                }

                is AdminTarget.Remote -> {
                    val answer = writeConfig(target.node, changes.values)
                    delay(answer ?: NO_ANSWER_AFTER)
                    if (answer == null) AppResult.Err(AppError.Timeout("write config")) else AppResult.Ok(Unit)
                }
            }
        }

    private suspend fun open(
        target: GatewayTarget,
        scenario: Scenario,
    ): GatewayInfo {
        state.value = ConnectionState.Connecting(target)
        val opened = Session(target, scenario, clock, state, received)
        session = opened
        opened.handshake()
        player = scope.launch { opened.play() }
        return opened.info
    }

    private suspend fun close() {
        if (session == null) return
        state.value = ConnectionState.Disconnecting
        player?.cancelAndJoin()
        player = null
        session = null
        state.value = ConnectionState.Idle
    }

    private companion object {
        /** What the caller waits to know that a node did not answer. */
        val NO_ANSWER_AFTER: Duration = 5.seconds
    }
}

private suspend fun <T> Session?.use(action: suspend Session.() -> AppResult<T>): AppResult<T> =
    if (this == null) AppResult.Err(AppError.NotConnected) else action()
