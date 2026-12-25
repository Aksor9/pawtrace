package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RadioSettings
import kotlin.time.Duration

/** A simulation that is playing, from a connection to its end. */
internal class Session(
    private val target: GatewayTarget,
    private val scenario: Scenario,
    private val clock: Clock,
    private val state: MutableStateFlow<ConnectionState>,
    private val events: FlowCollector<MeshEvent>,
) {
    private val simulation = Simulation(scenario, clock.now())

    /** Protects [simulation], [commands] and [config]. */
    private val mutex = Mutex()

    /** Says that the agenda changed while [play] was waiting. */
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private var commands = 0L
    private var config =
        with(FactoryConfiguration) {
            val isPublic = MAIN_CHANNEL in scenario.gateway.publicChannels
            copy(region = scenario.gateway.region, mainChannel = if (isPublic) mainChannel else PrivateChannel)
        }

    val info: GatewayInfo
        get() =
            with(scenario.gateway) {
                GatewayInfo(
                    nodeNum = NodeNum(nodeNum),
                    firmware = firmware,
                    hwModel = hwModel,
                    hasGps = positionIntervalSec != null,
                    publicChannels =
                        publicChannels.filter { it != MAIN_CHANNEL }.toSet() +
                            setOfNotNull(MAIN_CHANNEL.takeIf { config.mainChannel?.isPublic == true }),
                    radio = with(radio) { RadioSettings(bandwidthKhz, spreadingFactor, codingRate, dutyCycle) },
                )
            }

    suspend fun handshake() {
        state.value = ConnectionState.Handshaking(target)
        mutex.withLock { simulation.handshake(now()) }.forEach { events.emit(it) }
        state.value = ConnectionState.Ready(target, info)
    }

    /** Makes everything happen when it is due. It never ends. */
    suspend fun play() {
        while (true) {
            val next = mutex.withLock { simulation.nextAt }
            val wait = next?.let { simulation.instantOf(it) - clock.now() } ?: Duration.INFINITE
            // If a command changes the agenda, the wait starts again with what is now first.
            val changed = wait.isPositive() && withTimeoutOrNull(wait) { changes.receive() } != null
            if (!changed) mutex.withLock { simulation.advance() }.forEach { notice(it.what) }
        }
    }

    suspend fun command(
        node: NodeNum,
        send: Orders.(CommandHandle, Duration) -> Unit,
    ): CommandHandle =
        mutex.withLock {
            val command = CommandHandle(CommandId(++commands), node)
            simulation.orders.send(command, now())
            changes.trySend(Unit)
            command
        }

    /** Real time that [node] takes to accept the change, or `null` if it never does. */
    suspend fun writeConfig(
        node: NodeNum,
        wanted: NodeConfiguration,
    ): Duration? =
        mutex.withLock {
            val now = now()
            val accepted = simulation.orders.writeConfig(node, wanted, now)
            changes.trySend(Unit)
            accepted?.let { (it - now) / scenario.timeScale }
        }

    suspend fun readConfig(): NodeConfiguration = mutex.withLock { config }

    /** As a real one, the gateway restarts to use them, and the connection ends for a while. */
    suspend fun writeConfig(wanted: NodeConfiguration): Unit =
        mutex.withLock {
            config = config.updatedWith(wanted)
            simulation.restartGateway(now())
            changes.trySend(Unit)
        }

    private suspend fun notice(happening: Happening) {
        when (happening) {
            is Happening.Received -> {
                if (state.value is ConnectionState.Ready) events.emit(happening.event)
            }

            is Happening.Link -> {
                if (happening.up) handshake() else state.value = ConnectionState.Reconnecting(target, attempt = 1)
            }
        }
    }

    /** Time of the simulation. */
    private fun now(): Duration = (clock.now() - simulation.instantOf(Duration.ZERO)) * scenario.timeScale

    private companion object {
        const val MAIN_CHANNEL = 0
    }
}
