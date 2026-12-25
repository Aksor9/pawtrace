package org.pawtrace.core.meshsimulator

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.json.StrictJson
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum

/**
 * Finds scenarios by their identifier.
 *
 * @param read content of the scenario with an identifier, or `null` if there is none.
 */
public class ScenarioReader(
    private val read: (id: String) -> String? = ::readBundled,
) {
    /** The scenario, or an error that names the wrong field. */
    public fun find(id: String): AppResult<Scenario> {
        val text = id.takeIf(ID::matches)?.let(read) ?: return AppResult.Err(AppError.NotFound("scenario"))
        return parse(text)
    }

    public companion object {
        private val ID = Regex("[a-z0-9-]+")

        /** Scenarios that come with the app. */
        public val BUNDLED: List<String> =
            listOf(
                "demo",
                "walk",
                "lost-dog",
                "battery-drain",
                "gateway-flaps",
                "herd-100",
                "bad-time",
                "duplicates",
                "collar-dropped",
                "factory-collar",
            )

        public fun parse(text: String): AppResult<Scenario> =
            StrictJson.decode(Scenario.serializer(), text).flatMap { scenario ->
                val wrong = checks(scenario).firstOrNull { (_, valid) -> !valid }
                if (wrong == null) AppResult.Ok(scenario) else AppResult.Err(AppError.InvalidInput(wrong.first))
            }

        private fun readBundled(id: String): String? =
            ScenarioReader::class.java
                .getResourceAsStream("/scenarios/$id.json")
                ?.use { it.readBytes().decodeToString() }
    }
}

private fun checks(scenario: Scenario): List<Pair<String, Boolean>> =
    listOf(
        "timeScale" to (scenario.timeScale > 0.0),
        "gateway.nodeNum" to isNodeNum(scenario.gateway.nodeNum),
        "gateway.disconnections" to scenario.gateway.disconnections.all { it.atSec >= 0 && it.durationSec > 0 },
        "gateway.battery" to (scenario.gateway.battery?.let(::isValid) ?: true),
        "gateway.channelUtilizationPct" to (scenario.gateway.channelUtilizationPct in PERCENT),
        "gateway.telemetryIntervalSec" to (scenario.gateway.telemetryIntervalSec > 0),
        "gateway.positionIntervalSec" to (scenario.gateway.positionIntervalSec.let { it == null || it > 0 }),
        "user.start" to isPoint(scenario.user.start),
        "user.trajectory" to isValid(scenario.user.trajectory),
        "nodes" to hasUniqueNumbers(scenario),
    ) +
        scenario.nodes.flatMapIndexed {
            index,
            node,
            ->
            checks(node).map { (field, ok) -> "nodes[$index].$field" to ok }
        } +
        with(scenario.commandResponses) {
            listOf("requestPosition" to requestPosition, "sendText" to sendText, "writeConfig" to writeConfig)
                .map { (name, response) -> "commandResponses.$name" to isValid(response) }
        }

private fun checks(node: SimulatedNode): List<Pair<String, Boolean>> =
    listOf(
        "nodeNum" to isNodeNum(node.nodeNum),
        "count" to (node.count > 0),
        "start" to (node.start == null || isPoint(node.start)),
        "startSpreadM" to (node.startSpreadM >= 0.0),
        "trajectory" to isValid(node.trajectory),
        "positionIntervalSec" to (node.positionIntervalSec > 0),
        "telemetryIntervalSec" to (node.telemetryIntervalSec > 0),
        "precisionBits" to (node.precisionBits in 1..Int.SIZE_BITS),
        "gpsNoiseM" to (node.gpsNoiseM >= 0.0),
        "channelIndex" to (node.channelIndex >= 0),
        "battery" to isValid(node.battery),
        "nodeDbPositionAgeSec" to (node.nodeDbPositionAgeSec == null || node.nodeDbPositionAgeSec >= 0),
        "events" to node.events.all(::isValid),
    )

private val PERCENT = 0.0..100.0

private fun isNodeNum(value: Long) = runCatching { NodeNum(value) }.isSuccess

private fun isPoint(degrees: List<Double>) = degrees.size == 2 && runCatching { toPoint(degrees) }.isSuccess

private fun hasUniqueNumbers(scenario: Scenario): Boolean {
    val numbers = scenario.nodes.flatMap { it.nodeNum until it.nodeNum + it.count } + scenario.gateway.nodeNum
    return numbers.size == numbers.toSet().size
}

private fun isValid(battery: SimulatedBattery) = battery.startPct in PERCENT && battery.drainPctPerHour >= 0.0

private fun isValid(trajectory: Trajectory): Boolean =
    when (trajectory) {
        Trajectory.Static -> {
            true
        }

        is Trajectory.RandomWalk -> {
            trajectory.maxRadiusM > 0.0 && trajectory.speedMps >= 0.0
        }

        is Trajectory.Route -> {
            trajectory.speedMps > 0.0 &&
                trajectory.geometry.type == LINE_STRING &&
                trajectory.geometry.coordinates.size > 1 &&
                trajectory.geometry.coordinates.all { isPoint(it.reversed()) }
        }
    }

private fun isValid(event: NodeEvent): Boolean =
    event.atSec >= 0 &&
        when (event) {
            is NodeEvent.SignalLoss -> {
                event.durationSec > 0
            }

            is NodeEvent.Reboot -> {
                event.durationSec > 0
            }

            is NodeEvent.DuplicatePaths -> {
                event.durationSec > 0 && event.copies > 1
            }

            is NodeEvent.BadTime -> {
                event.durationSec > 0
            }

            is NodeEvent.SmartBroadcast -> {
                event.minDistanceM > 0.0 && event.minIntervalSec > 0 && event.maxIntervalSec >= event.minIntervalSec
            }

            is NodeEvent.PublicKeyChange, is NodeEvent.FactoryReset, is NodeEvent.CollarDropped -> {
                true
            }
        }

private fun isValid(response: ResponseModel): Boolean =
    response.probability in 0.0..1.0 &&
        response.delaySec.size == 2 &&
        response.delaySec.first() >= 0.0 &&
        response.delaySec.first() <= response.delaySec.last()

/** From latitude and longitude in degrees. */
internal fun toPoint(degrees: List<Double>): LatLonE7 = LatLonE7.ofDegrees(degrees.first(), degrees.last())
