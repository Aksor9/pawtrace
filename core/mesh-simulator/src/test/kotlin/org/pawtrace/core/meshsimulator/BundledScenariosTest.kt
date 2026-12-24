package org.pawtrace.core.meshsimulator

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import java.io.File
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class BundledScenariosTest {
    private val start = Instant.parse("2026-01-01T10:00:00Z")
    private val collarA = NodeNum(1001)
    private val collarB = NodeNum(1002)
    private val collarC = NodeNum(1003)

    private fun load(id: String) = assertIs<AppResult.Ok<Scenario>>(ScenarioReader().find(id), id).value

    private fun steps(id: String) = Simulation(load(id), start).stepsUntil(1.hours).toList()

    private fun events(id: String): List<MeshEvent> =
        steps(id).map { it.what }.filterIsInstance<Happening.Received>().map { it.event }

    private fun fixes(id: String): Map<NodeNum, List<PositionFix>> =
        events(id).filterIsInstance<MeshEvent.PositionReceived>().map { it.fix }.groupBy { it.nodeNum }

    private fun List<PositionFix>.gaps(): List<Duration> = zipWithNext { a, b -> b.rxTime - a.rxTime }

    @ParameterizedTest
    @MethodSource("ids")
    fun `every scenario loads, and all its nodes send positions`(id: String) {
        val scenario = load(id)
        assertEquals(id, scenario.id)
        assertEquals(scenario.collars.keys, fixes(id).keys - NodeNum(scenario.gateway.nodeNum))
    }

    @Test
    fun `the list has all the files`() {
        val files = File("src/main/resources/scenarios").list().orEmpty()
        assertEquals(files.map { it.removeSuffix(".json") }.toSet(), ScenarioReader.BUNDLED.toSet())
    }

    @Test
    fun `the demo has something to show from the first moment`() {
        val handshake = Simulation(load("demo"), start).handshake(Duration.ZERO)
        val animals = load("demo").nodes.map { NodeNum(it.nodeNum) }
        val remembered = handshake.filterIsInstance<MeshEvent.PositionReceived>().map { it.fix.nodeNum }
        assertEquals(animals, remembered)
        val batteries =
            events("demo")
                .filterIsInstance<MeshEvent.TelemetryReceived>()
                .map { it.telemetry }
                .filter { it.rxTime < start + 1.minutes && it.nodeNum in animals }
        assertEquals(animals.toSet(), batteries.map { it.nodeNum }.toSet())
        assertTrue(batteries.mapNotNull { it.batteryPct }.min() < 20)
        // One animal goes silent soon, so that the user sees how a position gets old.
        val silence =
            fixes("demo").getValue(animals[1]).zipWithNext().first { (a, b) ->
                b.rxTime - a.rxTime > 2.minutes
            }
        assertTrue(silence.first.rxTime < start + 3.minutes)
    }

    @Test
    fun `in the walk the animals stay near the user`() {
        val scenario = load("walk")
        val track = scenario.user.trajectory.toTrack(toPoint(scenario.user.start), Random(0))
        fixes("walk").values.flatten().sortedBy { it.rxTime }.forEach {
            assertTrue(Geodesy.distanceM(track.positionAt(it.rxTime - start), it.position) < 1_500)
        }
    }

    @Test
    fun `the lost dog reappears far away after a long silence, with an old position in the handshake`() {
        val lost = fixes("lost-dog").getValue(collarA)
        assertTrue(lost.gaps().max() >= 30.minutes)
        assertTrue(Geodesy.distanceM(toPoint(load("lost-dog").user.start), lost.last().position) > 2_000)
        val remembered =
            Simulation(load("lost-dog"), start)
                .handshake(Duration.ZERO)
                .filterIsInstance<MeshEvent.PositionReceived>()
                .single()
                .fix
        assertEquals(PositionSource.NODEDB to 2.hours, remembered.source to start - remembered.fixTime)
    }

    @Test
    fun `one battery runs out`() {
        val levels =
            events("battery-drain")
                .filterIsInstance<MeshEvent.TelemetryReceived>()
                .map { it.telemetry }
                .groupBy({ it.nodeNum }, { it.batteryPct ?: -1 })
        assertTrue(levels.getValue(collarA).last() <= 2)
        assertTrue(levels.getValue(collarB).last() > 80)
        assertTrue(fixes("battery-drain").getValue(collarA).last().rxTime < start + 38.minutes)
    }

    @Test
    fun `the gateway comes back after each disconnection`() {
        val links = steps("gateway-flaps").map { it.what }.filterIsInstance<Happening.Link>().map { it.up }
        assertEquals(listOf(false, true, false, true, false, true, false, true), links)
    }

    @Test
    fun `the herd has one hundred animals with their own names`() {
        val names =
            Simulation(
                load("herd-100"),
                start,
            ).handshake(Duration.ZERO).filterIsInstance<MeshEvent.NodeUpdated>()
        assertEquals(101, names.distinctBy { it.node.longName }.size)
    }

    @Test
    fun `clocks are wrong in three ways`() {
        val fixes = fixes("bad-time")
        val errors = { node: NodeNum -> fixes.getValue(node).map { it.fixTime - it.rxTime } }
        assertTrue(errors(collarA).any { it < (-7_000).days })
        assertTrue(errors(collarB).any { it > 59.minutes })
        assertTrue(fixes.getValue(collarC).any { it.timeApproximate })
        fixes.values.forEach { assertTrue((it.last().rxTime - it.last().fixTime) in Duration.ZERO..1.seconds) }
    }

    @Test
    fun `packets arrive up to three times`() {
        val fixes = fixes("duplicates")
        assertEquals(3, fixes.getValue(collarA).groupBy { it.packetId }.maxOf { it.value.size })
        assertEquals(1, fixes.getValue(collarB).groupBy { it.packetId }.maxOf { it.value.size })
    }

    @Test
    fun `the dropped collar stays in a place, within the noise of its GPS`() {
        val dropped = fixes("collar-dropped").getValue(collarA).filter { it.rxTime >= start + 20.minutes }
        assertTrue(dropped.size >= 39)
        assertTrue(dropped.all { Geodesy.distanceM(it.position, dropped.first().position) < 30 })
        assertTrue(dropped.distinctBy { it.position }.size > 1)
    }

    @Test
    fun `a factory collar has its own pace and sends only the position`() {
        val fixes = fixes("factory-collar")
        // It walks 100 m in about two minutes. When it turns around it needs more to get away.
        assertTrue(fixes.getValue(collarA).gaps().all { it in 2.minutes..6.minutes })
        assertEquals(setOf(15.minutes), fixes.getValue(collarB).gaps().toSet())
        assertTrue(
            fixes.values.flatten().all { it.altitudeM == null && it.pdop == null && it.satellitesInView == null },
        )
    }

    companion object {
        @JvmStatic
        fun ids(): List<String> = ScenarioReader.BUNDLED
    }
}
