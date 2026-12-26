package org.pawtrace.core.meshsimulator

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ScenarioReaderTest {
    @Test
    fun `reads every field of a scenario`() {
        val scenario = assertIs<AppResult.Ok<Scenario>>(ScenarioReader.parse(FULL)).value
        assertEquals(42, scenario.seed)
        assertEquals(listOf(TimeWindow(atSec = 100, durationSec = 20)), scenario.gateway.disconnections)
        val (walker, router) = scenario.nodes
        assertEquals(Trajectory.RandomWalk(maxRadiusM = 400.0, speedMps = 1.5), walker.trajectory)
        assertEquals(SimulatedBattery(startPct = 90.0, drainPctPerHour = 4.0), walker.battery)
        assertEquals(
            listOf(
                NodeEvent.SignalLoss(atSec = 900, durationSec = 600),
                NodeEvent.Reboot(atSec = 1, durationSec = 2),
                NodeEvent.PublicKeyChange(atSec = 3),
                NodeEvent.DuplicatePaths(atSec = 4, durationSec = 5, copies = 3),
                NodeEvent.BadTime(atSec = 6, durationSec = 7, offsetSec = -3600),
                NodeEvent.CollarDropped(atSec = 8),
                NodeEvent.FactoryReset(atSec = 9),
                NodeEvent.SmartBroadcast(atSec = 0, minDistanceM = 100.0, minIntervalSec = 30, maxIntervalSec = 900),
            ),
            walker.events,
        )
        val route = assertIs<Trajectory.Route>(router.trajectory)
        assertEquals(listOf(listOf(0.85, 42.69), listOf(0.86, 42.7)), route.geometry.coordinates)
        assertEquals(
            ResponseModel(probability = 0.8, delaySec = listOf(5.0, 20.0)),
            scenario.commandResponses.requestPosition,
        )
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            """"timeScale": 1.0 | "timeScale": 0 | timeScale""",
            """"nodeNum": 1, | "nodeNum": -1, | gateway.nodeNum""",
            """"durationSec": 20 | "durationSec": 0 | gateway.disconnections""",
            """[42.6955, 0.8520] | [142.6955, 0.8520] | user.start""",
            """[42.6955, 0.8520] | [42.6955] | user.start""",
            """"type": "static" | "type": "random_walk", "maxRadiusM": 0, "speedMps": 1 | user.trajectory""",
            """"nodeNum": 1002 | "nodeNum": 1001 | nodes""",
            """"positionIntervalSec": 60 | "positionIntervalSec": 0 | nodes[0].positionIntervalSec""",
            """"startPct": 90 | "startPct": 101 | nodes[0].battery""",
            """"copies": 3 | "copies": 1 | nodes[0].events""",
            """"maxIntervalSec": 900 | "maxIntervalSec": 10 | nodes[0].events""",
            """[0.86, 42.7] | [42.7, 190] | nodes[1].trajectory""",
            """"LineString" | "Point" | nodes[1].trajectory""",
            """"probability": 0.8 | "probability": 8 | commandResponses.requestPosition""",
            """[5, 20] | [20, 5] | commandResponses.requestPosition""",
        ],
    )
    fun `names the field that is wrong`(
        valid: String,
        wrong: String,
        field: String,
    ) {
        check(valid in FULL) { valid }
        assertEquals(AppResult.Err(AppError.InvalidInput(field)), ScenarioReader.parse(FULL.replaceFirst(valid, wrong)))
    }

    @Test
    fun `a typo in the name of a field is an error`() {
        assertIs<AppResult.Err>(ScenarioReader.parse(FULL.replace("\"seed\"", "\"sed\"")))
        assertIs<AppResult.Err>(ScenarioReader.parse("{"))
    }

    @Test
    fun `an unknown scenario or a path is not found`() {
        val reader = ScenarioReader()
        assertEquals(AppResult.Err(AppError.NotFound("scenario")), reader.find("none"))
        assertEquals(AppResult.Err(AppError.NotFound("scenario")), reader.find("../scenarios/walk"))
    }

    private companion object {
        val FULL =
            """
            {
              "id": "full",
              "seed": 42,
              "timeScale": 1.0,
              "gateway": {
                "nodeNum": 1, "longName": "My gateway", "firmware": "2.7.0",
                "disconnections": [ { "atSec": 100, "durationSec": 20 } ]
              },
              "user": { "start": [42.6955, 0.8520], "trajectory": { "type": "static" } },
              "nodes": [
                {
                  "nodeNum": 1001,
                  "longName": "Collar A",
                  "role": "TRACKER",
                  "positionIntervalSec": 60,
                  "trajectory": { "type": "random_walk", "maxRadiusM": 400, "speedMps": 1.5 },
                  "battery": { "startPct": 90, "drainPctPerHour": 4 },
                  "events": [
                    { "atSec": 900, "type": "signal_loss", "durationSec": 600 },
                    { "atSec": 1, "type": "node_reboot", "durationSec": 2 },
                    { "atSec": 3, "type": "public_key_change" },
                    { "atSec": 4, "type": "duplicate_paths", "durationSec": 5, "copies": 3 },
                    { "atSec": 6, "type": "bad_time", "durationSec": 7, "offsetSec": -3600 },
                    { "atSec": 8, "type": "collar_dropped" },
                    { "atSec": 9, "type": "factory_reset" },
                    {
                      "atSec": 0, "type": "smart_broadcast",
                      "minDistanceM": 100, "minIntervalSec": 30, "maxIntervalSec": 900
                    }
                  ]
                },
                {
                  "nodeNum": 1002,
                  "longName": "Collar B",
                  "trajectory": {
                    "type": "geojson_route",
                    "geometry": { "type": "LineString", "coordinates": [[0.85, 42.69], [0.86, 42.7]] },
                    "speedMps": 1.2
                  }
                }
              ],
              "commandResponses": { "requestPosition": { "probability": 0.8, "delaySec": [5, 20] } }
            }
            """.trimIndent()
    }
}
