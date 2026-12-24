package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** From the packet with another key to whom the positions go to (SDD §15.2). */
class KeyChangeTest {
    private val collar = NodeNum(1001)
    private val nala = Samples.subject("Nala")
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val pipeline =
        IngestionPipeline(
            positions,
            nodes,
            InMemoryTelemetryRepository(),
            PositionAttribution(nodes, InMemoryOutingRepository(), groupChannel = { null }),
            InMemorySettingsRepository(),
            MaskingLogger(SecretMasker()) {},
        )

    /** Its key changes after ten minutes. */
    private val simulation =
        Simulation(
            Scenario(
                id = "test",
                seed = 42,
                gateway = SimulatedGateway(nodeNum = 1, longName = "My gateway", firmware = "2.7.0"),
                user = SimulatedUser(listOf(0.85, 42.69)),
                nodes =
                    listOf(
                        SimulatedNode(
                            nodeNum = collar.value,
                            longName = "Collar",
                            trajectory = Trajectory.RandomWalk(maxRadiusM = 400.0, speedMps = 1.5),
                            events = listOf(NodeEvent.PublicKeyChange(600)),
                        ),
                    ),
            ),
            Samples.START,
        )

    private suspend fun walkUntil(end: Duration) =
        pipeline.run(
            simulation
                .stepsUntil(end)
                .mapNotNull { (it.what as? Happening.Received)?.event }
                .asFlow(),
        )

    private suspend fun minutesOfNala() =
        positions
            .track(nala.id, since = Samples.START)
            .first()
            .map { (it.rxTime - Samples.START).inWholeMinutes }

    @Test
    fun `the positions wait until the user trusts the new key`() =
        runTest {
            pipeline.run(simulation.handshake(Duration.ZERO).asFlow())
            assertEquals(AppResult.Ok(Unit), nodes.assign(nala.id, collar, Samples.START))
            walkUntil(20.minutes)
            assertTrue(
                nodes.assignments
                    .first()
                    .single()
                    .isSuspect,
            )
            val before = minutesOfNala()
            assertTrue(before.isNotEmpty() && before.all { it <= 10 }, "$before")

            assertEquals(AppResult.Ok(Unit), nodes.trustNewKey(collar, Samples.START + 20.minutes))
            walkUntil(25.minutes)
            val after = minutesOfNala() - before.toSet()
            assertTrue(after.first() in 18..20, "The last one that was waiting: $after")
            assertEquals(6, after.size, "$after")
        }
}
