package org.pawtrace.core.meshsimulator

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
 * @param connected the node that the phone talks to. Only that of the user tells what happens in the mesh.
 */
internal class Simulation(
    private val scenario: Scenario,
    private val start: Instant,
    private val nodes: SimulatedNodes = SimulatedNodes(scenario),
    private val connected: NodeNum = nodes.gateway,
) {
    private val agenda = Agenda()
    private val packets: Packets
    private val broadcasts: Broadcasts
    private val collars: Map<NodeNum, Collar>

    /** What the user asks the collars. */
    val orders: Orders

    init {
        val userStart = toPoint(scenario.user.start)
        val userTrack = scenario.user.trajectory.toTrack(userStart, Random(scenario.seed))
        packets = Packets(userTrack, ::instantOf)
        broadcasts = Broadcasts(agenda, packets, ::instantOf)
        collars =
            scenario.nodes
                .flatMap { spec -> spec.each().map { (num, _) -> Collar(num, spec, nodes, userStart, scenario.seed) } }
                .associateBy { it.num }
        orders = Orders(scenario, collars, agenda, packets, broadcasts)
        if (connected == nodes.gateway) startMesh(userTrack)
    }

    private fun startMesh(userTrack: Track) {
        collars.values.forEach { collar ->
            collar.spec.nodeDbPositionAgeSec?.let { packets.rememberStart(collar, age = it.seconds) }
            broadcasts.start(collar)
        }
        GatewayReports(scenario.gateway, userTrack, agenda, ::instantOf).start()
        scenario.gateway.disconnections.forEach { cutLink(it.atSec.seconds, it.durationSec.seconds) }
    }

    /** The phone loses the gateway for the [duration]. */
    private fun cutLink(
        at: Duration,
        duration: Duration,
    ) {
        agenda.add(at) { listOf(Happening.Link(up = false)) }
        agenda.add(at + duration) { listOf(Happening.Link(up = true)) }
    }

    /** It takes a moment to start, so that whoever asked for it gets the answer first. */
    fun restartNode(at: Duration): Unit = cutLink(at + RESTART_DELAY, RESTART_DURATION)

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
        if (connected != nodes.gateway) return listOf(MeshEvent.NodeUpdated(packets.node(collars.getValue(connected))))
        val gateway =
            Node(
                connected,
                longName = nodes.configurationOf(connected).name?.long,
                hwModel = scenario.gateway.hwModel,
                firmware = scenario.gateway.firmware,
                publicKey = nodes.contactOf(connected)?.publicKey,
            )
        return listOf(MeshEvent.NodeUpdated(gateway)) +
            collars.values.filter { nodes.isKnown(it.num) }.flatMap { collar ->
                listOfNotNull(MeshEvent.NodeUpdated(packets.node(collar)), packets.remembered(collar.num, at))
            }
    }
}

private val RESTART_DELAY = 1.seconds
private val RESTART_DURATION = 10.seconds
