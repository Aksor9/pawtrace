package org.pawtrace.core.meshsimulator

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val START = Instant.parse("2026-01-01T10:00:00Z")
private val HOME = listOf(42.6955, 0.8520)
private val COLLAR = NodeNum(1001)

/** An animal that walks, with an exact GPS so that the tests see only its movement. */
private val WALKER =
    SimulatedNode(
        nodeNum = COLLAR.value,
        longName = "Collar A",
        trajectory = Trajectory.RandomWalk(maxRadiusM = 400.0, speedMps = 1.5),
        gpsNoiseM = 0.0,
    )

private fun scenario(
    vararg nodes: SimulatedNode,
    seed: Long = 42,
    timeScale: Double = 1.0,
    responses: CommandResponses = CommandResponses(),
) = Scenario(
    id = "test",
    seed = seed,
    timeScale = timeScale,
    gateway = SimulatedGateway(nodeNum = 1, longName = "My gateway", firmware = "2.7.0"),
    user = SimulatedUser(HOME),
    nodes = nodes.toList(),
    commandResponses = responses,
)

private fun Simulation.eventsUntil(end: Duration): List<MeshEvent> =
    stepsUntil(end)
        .map { it.what }
        .filterIsInstance<Happening.Received>()
        .map { it.event }
        .toList()

private fun Scenario.eventsUntil(end: Duration) = Simulation(this, START).eventsUntil(end)

private fun List<MeshEvent>.fixes(): List<PositionFix> = filterIsInstance<MeshEvent.PositionReceived>().map { it.fix }

private fun List<MeshEvent>.nodes(): List<Node> = filterIsInstance<MeshEvent.NodeUpdated>().map { it.node }

private fun Scenario.fixesUntil(end: Duration) = eventsUntil(end).fixes()

/** Seconds from the connection until the reception. */
private val PositionFix.second: Double get() = (rxTime - START).inWholeMilliseconds / 1_000.0

class SimulationTest {
    @Test
    fun `the same scenario with the same seed gives the same events`() {
        val busy =
            scenario(
                WALKER.copy(
                    count = 5,
                    startSpreadM = 200.0,
                    gpsNoiseM = 3.0,
                    events = listOf(NodeEvent.DuplicatePaths(0, 1_000, 3), NodeEvent.PublicKeyChange(500)),
                ),
            )
        assertEquals(busy.eventsUntil(2.hours), busy.eventsUntil(2.hours))
        assertNotEquals(busy.eventsUntil(2.hours), busy.copy(seed = 43).eventsUntil(2.hours))
    }

    @Test
    fun `a collar sends with its interval, and positions move but stay in the radius`() {
        val fixes = scenario(WALKER).fixesUntil(3.hours)
        assertEquals(180, fixes.size)
        assertEquals(setOf(60_000L), fixes.zipWithNext { a, b -> (b.rxTime - a.rxTime).inWholeMilliseconds }.toSet())
        val home = toPoint(HOME)
        assertTrue(fixes.all { Geodesy.distanceM(home, it.position) <= 401 })
        val steps = fixes.zipWithNext { a, b -> Geodesy.distanceM(a.position, b.position) }
        assertTrue(steps.max() in 30.0..91.0, "It walks at 1.5 m/s")
    }

    @Test
    fun `a route is walked at its speed, there and back`() {
        val line = LineString(coordinates = listOf(listOf(0.85, 42.69), listOf(0.85, 42.691), listOf(0.85, 42.692)))
        val track = Trajectory.Route(line, speedMps = 1.0).toTrack(toPoint(HOME), Random(1))
        val from = LatLonE7.ofDegrees(42.69, 0.85)
        val length = Geodesy.distanceM(from, LatLonE7.ofDegrees(42.692, 0.85))
        val distanceAfter = { seconds: Double -> Geodesy.distanceM(from, track.positionAt(seconds.seconds)) }
        assertEquals(0.0, distanceAfter(0.0), 0.1)
        assertEquals(150.0, distanceAfter(150.0), 0.1)
        assertEquals(length, distanceAfter(length), 0.1)
        assertEquals(length - 50, distanceAfter(length + 50), 0.1)
        assertEquals(10.0, distanceAfter(2 * length + 10), 0.1)
    }

    @Test
    fun `nothing arrives while the signal is lost`() {
        val fixes = scenario(WALKER.copy(events = listOf(NodeEvent.SignalLoss(900, 600)))).fixesUntil(1.hours)
        assertEquals(50, fixes.size)
        assertTrue(fixes.none { it.second >= 900 && it.second < 1_500 })
    }

    @Test
    fun `a node is silent while it reboots, and introduces itself afterwards`() {
        val events = scenario(WALKER.copy(events = listOf(NodeEvent.Reboot(600, 120)))).eventsUntil(1.hours)
        assertTrue(events.fixes().none { it.second >= 600 && it.second < 720 })
        assertEquals(START + 720.seconds, events.nodes().single().lastHeardAt)
    }

    @Test
    fun `a new public key is announced`() {
        val simulation = Simulation(scenario(WALKER.copy(events = listOf(NodeEvent.PublicKeyChange(600)))), START)
        val known = simulation.handshake(Duration.ZERO).nodes().last()
        val announced = simulation.eventsUntil(1.hours).nodes().single()
        assertEquals(COLLAR, announced.num)
        assertNotEquals(known.publicKey, announced.publicKey)
    }

    @Test
    fun `copies of a packet are equal except for how they arrived`() {
        val fixes = scenario(WALKER.copy(events = listOf(NodeEvent.DuplicatePaths(0, 3_600, 3)))).fixesUntil(1.hours)
        val packets = fixes.groupBy { it.packetId }
        assertEquals(60, packets.size)
        // The copies of the last packet can arrive later.
        packets.values.toList().dropLast(1).forEach { copies ->
            assertEquals(setOf(0, 1, 2), copies.map { it.reception.hopsAway }.toSet())
            assertEquals(1, copies.distinctBy { it.position to it.fixTime }.size)
            assertEquals(3, copies.distinctBy { it.rxTime }.size)
        }
    }

    @Test
    fun `a wrong clock affects the time of the fix but not the reception`() {
        val events = listOf(NodeEvent.BadTime(0, 600, offsetSec = -3_600), NodeEvent.BadTime(600, 600))
        val (wrong, rest) = scenario(WALKER.copy(events = events)).fixesUntil(1.hours).partition { it.second < 600 }
        val (unknown, right) = rest.partition { it.second < 1_200 }
        assertEquals(setOf(3_600L), wrong.map { (it.rxTime - it.fixTime).inWholeSeconds }.toSet())
        assertTrue(unknown.isNotEmpty() && unknown.all { it.timeApproximate })
        assertTrue(right.isNotEmpty() && right.all { !it.timeApproximate && it.rxTime - it.fixTime < 1.seconds })
    }

    @Test
    fun `a collar that falls off stays there`() {
        val fixes = scenario(WALKER.copy(events = listOf(NodeEvent.CollarDropped(1_800)))).fixesUntil(1.hours)
        assertTrue(fixes.filter { it.second < 1_800 }.distinctBy { it.position }.size > 20)
        assertEquals(1, fixes.filter { it.second >= 1_800 }.distinctBy { it.position }.size)
    }

    @Test
    fun `with smart broadcast a collar at rest sends less than one that moves`() {
        val smart = NodeEvent.SmartBroadcast(0, minDistanceM = 100.0, minIntervalSec = 30, maxIntervalSec = 900)
        val intervals = { node: SimulatedNode ->
            scenario(node.copy(events = listOf(smart)))
                .fixesUntil(3.hours)
                .zipWithNext { a, b -> (b.rxTime - a.rxTime).inWholeSeconds }
        }
        assertEquals(setOf(900L), intervals(WALKER.copy(trajectory = Trajectory.Static)).toSet())
        val moving = intervals(WALKER)
        assertTrue(moving.all { it in 30..900 } && moving.average() < 300, "$moving")
    }

    @Test
    fun `the battery drains until the node goes silent`() {
        val node = WALKER.copy(battery = SimulatedBattery(startPct = 10.0, drainPctPerHour = 5.0))
        val events = scenario(node).eventsUntil(4.hours)
        val levels = events.filterIsInstance<MeshEvent.TelemetryReceived>().map { it.telemetry.batteryPct ?: -1 }
        assertEquals(levels.sortedDescending(), levels)
        assertEquals(8, levels.size)
        assertEquals(120, events.fixes().size)
    }

    @Test
    fun `optional fields arrive only if the node sends them`() {
        val fix = scenario(WALKER.copy(positionFlags = emptySet())).fixesUntil(5.minutes).first()
        assertEquals(listOf(null, null, null), listOf(fix.altitudeM, fix.pdop, fix.satellitesInView))
        val complete = scenario(WALKER).fixesUntil(5.minutes).first()
        assertTrue(listOf(complete.altitudeM, complete.pdop, complete.satellitesInView).none { it == null })
    }

    @Test
    fun `less precision moves positions to the centre of a cell`() {
        val point = LatLonE7(426_955_000, -8_520_000)
        assertEquals(point, truncate(point, 32))
        val truncated = truncate(point, 16)
        assertEquals(truncated, truncate(truncated, 16))
        assertTrue(Geodesy.distanceM(point, truncated) in 1.0..520.0)
        assertEquals(1, scenario(WALKER.copy(precisionBits = 8)).fixesUntil(1.hours).distinctBy { it.position }.size)
    }

    @Test
    fun `the node database is as old as the last position that the gateway heard`() {
        val simulation = Simulation(scenario(WALKER.copy(nodeDbPositionAgeSec = 7_200)), START)
        val before = simulation.handshake(Duration.ZERO).fixes().single()
        assertEquals(PositionSource.NODEDB, before.source)
        assertEquals(START - 2.hours, before.fixTime)
        assertNull(before.toNode().lastHeardAt)

        val last = simulation.eventsUntil(10.minutes).fixes().last()
        val after = simulation.handshake(1.hours).fixes().single()
        assertEquals(last.position to last.fixTime, after.position to after.fixTime)
        assertEquals(START + 1.hours, after.rxTime)
    }

    @Test
    fun `the gateway knows its nodes from the first handshake`() {
        val nodes = Simulation(scenario(WALKER.copy(count = 2)), START).handshake(Duration.ZERO).nodes()
        assertEquals(listOf("My gateway", "Collar A 1", "Collar A 2"), nodes.map { it.longName })
        assertEquals(listOf(1L, 1001L, 1002L), nodes.map { it.num.value })
        assertEquals(3, nodes.distinctBy { it.publicKey }.size)
    }

    @Test
    fun `time can go faster`() {
        val fixes = scenario(WALKER, timeScale = 60.0).fixesUntil(1.hours)
        assertEquals(60, fixes.size)
        assertTrue(fixes.last().rxTime - START <= 1.minutes)
    }

    private fun statuses(
        node: SimulatedNode,
        probability: Double,
        target: NodeNum = COLLAR,
    ): List<Any> {
        val responses = CommandResponses(requestPosition = ResponseModel(probability, listOf(5.0, 20.0)))
        // The first broadcast would be mixed with the answer.
        val quiet = node.copy(positionIntervalSec = 100_000, telemetryIntervalSec = 100_000)
        val simulation = Simulation(scenario(quiet, responses = responses), START)
        simulation.orders.requestPosition(CommandHandle(CommandId(7), target), at = 10.seconds)
        return simulation
            .stepsUntil(30.seconds)
            .onEach { assertTrue(it.at == 10.seconds || it.at in 15.seconds..30.seconds) }
            .map { (it.what as Happening.Received).event }
            .map { if (it is MeshEvent.CommandResult) it.status else it::class }
            .toList()
    }

    @Test
    fun `a position request is answered with a position`() {
        val expected =
            listOf(
                CommandStatus.SENT,
                CommandStatus.ACKNOWLEDGED,
                MeshEvent.PositionReceived::class,
                CommandStatus.ANSWERED,
            )
        assertEquals(expected, statuses(WALKER, probability = 1.0))
    }

    @Test
    fun `nobody answers without luck, without signal or without node`() {
        val ignored = listOf(CommandStatus.SENT, CommandStatus.EXPIRED)
        assertEquals(ignored, statuses(WALKER, probability = 0.0))
        assertEquals(ignored, statuses(WALKER.copy(events = listOf(NodeEvent.SignalLoss(0, 60))), probability = 1.0))
        assertEquals(ignored, statuses(WALKER, probability = 1.0, target = NodeNum(99)))
    }

    @Test
    fun `a change of the interval replaces the previous one, smart broadcast included`() {
        val smart = NodeEvent.SmartBroadcast(0, minDistanceM = 100.0, minIntervalSec = 30, maxIntervalSec = 900)
        val simulation = Simulation(scenario(WALKER.copy(events = listOf(smart))), START)
        val accepted =
            checkNotNull(
                simulation.orders.writeConfig(COLLAR, NodeConfiguration(positionBroadcastSec = 10), at = 1.minutes),
            )
        assertTrue(accepted in 61.seconds..65.seconds)
        val fixes = simulation.eventsUntil(10.minutes).fixes().filter { it.rxTime > START + accepted }
        val intervals = fixes.zipWithNext { a, b -> (b.rxTime - a.rxTime).inWholeMilliseconds }
        assertEquals(setOf(10_000L), intervals.toSet())
        assertNull(simulation.orders.writeConfig(NodeNum(99), NodeConfiguration(gpsUpdateSec = 5), at = 11.minutes))
    }
}
