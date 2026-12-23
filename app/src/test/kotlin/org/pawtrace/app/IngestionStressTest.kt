package org.pawtrace.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.ingestion.PositionOutcome
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.meshsimulator.ScenarioReader
import org.pawtrace.core.meshsimulator.SimulatedMeshGateway
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** No position is lost and none is repeated, from the gateway to the database (RNF-REL-01). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class IngestionStressTest {
    private val storage = PawTraceStorage.open(ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
    private val logged = mutableListOf<String>()
    private val pipeline =
        IngestionPipeline(
            storage.positions,
            storage.nodes,
            storage.telemetry,
            PositionAttribution(storage.nodes, storage.outings) { null },
            InMemorySettingsRepository(),
            MaskingLogger(SecretMasker()) { logged += it.message },
        )

    /** Delays take no time, so the simulator goes as fast as the database allows. */
    private fun TestScope.gateway() =
        SimulatedMeshGateway(
            backgroundScope,
            Clock { Samples.START + testScheduler.currentTime.milliseconds },
            ScenarioReader { SCENARIO },
        )

    @Test
    fun `ten thousand packets at full speed`() =
        runTest(timeout = 5.minutes) {
            val nala = SubjectId("nala")
            storage.subjects.saveSpecies(Samples.DOG)
            storage.subjects.save(Samples.subject("nala"))
            storage.nodes.update(Node(COLLAR))
            storage.nodes.assign(nala, COLLAR, Samples.START)

            val gateway = gateway()
            val generated = mutableListOf<Pair<NodeNum, Long?>>()
            val events =
                gateway.events
                    .onEach { if (it is MeshEvent.PositionReceived) generated += it.fix.nodeNum to it.fix.packetId }
                    .transformWhile {
                        emit(it)
                        generated.size < PACKETS
                    }
            val ingestion = async { pipeline.run(events) }
            testScheduler.runCurrent()
            assertIs<AppResult.Ok<*>>(gateway.connect(GatewayTarget.Simulated("stress"), DefaultProtocolProfile.value))
            ingestion.await()
            gateway.disconnect()

            val unique = generated.toSet()
            assertEquals(PACKETS, generated.size)
            assertTrue(unique.size in PACKETS / 4..PACKETS / 2, "Most packets are copies: ${unique.size}")
            val stored =
                unique.map { it.first }.distinct().flatMap { node ->
                    val fixes =
                        storage.positions
                            .recent(node, limit = PACKETS)
                            .getOrNull()
                            .orEmpty()
                    fixes.map { it.nodeNum to it.packetId }
                }
            assertEquals(unique.size, stored.size)
            assertEquals(unique, stored.toSet())
            assertEquals(
                unique.count { it.first == COLLAR },
                storage.positions
                    .track(nala, Samples.START)
                    .first()
                    .size,
            )
            val expected =
                mapOf(
                    PositionOutcome.STORED to unique.size.toLong(),
                    PositionOutcome.DUPLICATE to (PACKETS - unique.size).toLong(),
                )
            assertEquals(expected, pipeline.statistics.value.positions)
            assertEquals(emptyList(), logged)
        }

    private companion object {
        const val PACKETS = 10_000
        val COLLAR = NodeNum(1001)
        val SCENARIO =
            """
            {
              "id": "stress",
              "seed": 11,
              "gateway": { "nodeNum": 1, "longName": "Gateway", "firmware": "2.7.0" },
              "user": { "start": [42.6955, 0.8520] },
              "nodes": [
                {
                  "nodeNum": 1001,
                  "longName": "Collar",
                  "count": 25,
                  "trajectory": { "type": "random_walk", "maxRadiusM": 500, "speedMps": 1.5 },
                  "positionIntervalSec": 10,
                  "events": [ { "type": "duplicate_paths", "atSec": 0, "durationSec": 86400, "copies": 3 } ]
                }
              ]
            }
            """.trimIndent()
    }
}
