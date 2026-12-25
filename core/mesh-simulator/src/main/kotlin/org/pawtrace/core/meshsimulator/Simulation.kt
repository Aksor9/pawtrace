package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The simulated mesh, as an agenda of things to happen. It knows nothing about real time or coroutines:
 * the same scenario, start and commands always give the same steps.
 *
 * Not safe for several threads.
 *
 * @param start instant of the connection. Simulated time runs [Scenario.timeScale] times faster from here.
 */
internal class Simulation(
    private val scenario: Scenario,
    private val start: Instant,
) {
    private val agenda = Agenda()
    private val commandRandom = Random(scenario.seed.inv())
    private val packets: Packets
    private val broadcasts: Broadcasts
    private val collars: Map<NodeNum, Collar>

    init {
        val userStart = toPoint(scenario.user.start)
        val userTrack = scenario.user.trajectory.toTrack(userStart, Random(scenario.seed))
        packets = Packets(userTrack, ::instantOf)
        broadcasts = Broadcasts(agenda, packets, ::instantOf)
        collars =
            scenario.nodes
                .flatMap { spec ->
                    spec.each().map { (num, name) -> Collar(num, name, spec, userStart, scenario.seed) }
                }.associateBy { it.num }
        collars.values.forEach { collar ->
            collar.spec.nodeDbPositionAgeSec?.let { packets.rememberStart(collar, age = it.seconds) }
            broadcasts.start(collar)
        }
        GatewayReports(scenario.gateway, userTrack, agenda, ::instantOf).start()
        scenario.gateway.disconnections.forEach { window ->
            agenda.add(window.atSec.seconds) { listOf(Happening.Link(up = false)) }
            agenda.add((window.atSec + window.durationSec).seconds) { listOf(Happening.Link(up = true)) }
        }
    }

    /** When the next thing happens, or `null` if nothing else will. */
    val nextAt: Duration? get() = agenda.nextAt

    fun advance(): List<Step> = agenda.advance()

    /** All the steps until [end], for tests that need no clock. */
    fun stepsUntil(end: Duration): Sequence<Step> =
        generateSequence { if ((nextAt ?: Duration.INFINITE) <= end) advance() else null }.flatten()

    /** Whole milliseconds, like the instants that the app stores. */
    fun instantOf(at: Duration): Instant =
        Instant.fromEpochMilliseconds((start + at / scenario.timeScale).toEpochMilliseconds())

    /**
     * What the gateway tells about the nodes that it knows, in each handshake. Its last position of each
     * one is there too, even if the phone was not connected when it arrived.
     */
    fun handshake(at: Duration): List<MeshEvent> {
        val gateway =
            with(scenario.gateway) {
                Node(NodeNum(nodeNum), longName = longName, hwModel = hwModel, firmware = firmware)
            }
        return listOf(MeshEvent.NodeUpdated(gateway)) +
            collars.values.flatMap { collar ->
                listOfNotNull(MeshEvent.NodeUpdated(packets.node(collar)), packets.remembered(collar.num, at))
            }
    }

    fun requestPosition(
        command: CommandHandle,
        at: Duration,
    ) = answer(command, at, scenario.commandResponses.requestPosition) { collar, time ->
        val position = MeshEvent.PositionReceived(packets.position(collar, time))
        listOf(CommandStatus.ACKNOWLEDGED.of(command), position, CommandStatus.ANSWERED.of(command))
    }

    fun sendText(
        command: CommandHandle,
        at: Duration,
    ) = answer(command, at, scenario.commandResponses.sendText) { _, _ ->
        listOf(CommandStatus.ACKNOWLEDGED.of(command))
    }

    /**
     * Changes the position interval of a remote node, or something else if [interval] is `null`.
     *
     * @return when the node accepts the change, or `null` if it never does.
     */
    fun changeInterval(
        node: NodeNum,
        interval: Duration?,
        at: Duration,
    ): Duration? {
        val response = scenario.commandResponses.writeConfig
        val time = at + response.delay()
        val succeeds = response.succeeds()
        val collar = collars[node]?.takeIf { succeeds && it.isHeardAt(time) } ?: return null
        if (interval != null) {
            agenda.add(time) {
                collar.changeInterval(interval)
                broadcasts.startPositions(collar, time + interval)
                emptyList()
            }
        }
        return time
    }

    private fun answer(
        command: CommandHandle,
        at: Duration,
        response: ResponseModel,
        reply: (Collar, Duration) -> List<MeshEvent>,
    ) {
        agenda.add(at) { listOf(Happening.Received(CommandStatus.SENT.of(command))) }
        val time = at + response.delay()
        val succeeds = response.succeeds()
        agenda.add(time) {
            val collar = collars[command.node]?.takeIf { succeeds && it.isHeardAt(time) }
            // The gateway repeats the packet, hears nothing and gives up.
            val events = collar?.let { reply(it, time) } ?: listOf(CommandStatus.EXPIRED.of(command))
            events.map(Happening::Received)
        }
    }

    private fun CommandStatus.of(command: CommandHandle) = MeshEvent.CommandResult(command, this)

    private fun ResponseModel.delay(): Duration {
        val (min, max) = delaySec
        return (min + (max - min) * commandRandom.nextDouble()).seconds
    }

    private fun ResponseModel.succeeds() = commandRandom.nextDouble() < probability
}
