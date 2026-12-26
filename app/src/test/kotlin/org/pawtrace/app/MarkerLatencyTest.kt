package org.pawtrace.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/**
 * From a packet of the gateway to what the map shows, with 100 animals (RNF-PERF-02). What is left is to draw one
 * frame.
 */
@RunWith(AndroidJUnit4::class)
class MarkerLatencyTest {
    private val storage = PawTraceStorage.open(ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
    private val settings = InMemorySettingsRepository()
    private val clock = Clock { Samples.START + 1.minutes }
    private val pipeline =
        IngestionPipeline(
            storage.positions,
            storage.nodes,
            storage.telemetry,
            PositionAttribution(storage.nodes, storage.outings) { null },
            settings,
            MaskingLogger(SecretMasker()) {},
        )
    private val animals =
        AnimalRecords(storage.subjects, storage.nodes, storage.positions, storage.intervals, settings)

    @Test
    fun `a new position reaches the map much sooner than in one second`() =
        runBlocking {
            storage.subjects.saveSpecies(Samples.DOG)
            COLLARS.forEach { (collar, subject) ->
                storage.subjects.save(Samples.subject(subject.value))
                storage.nodes.update(Node(collar))
                storage.nodes.assign(subject, collar, Samples.START)
            }
            val packets = Channel<MeshEvent>(Channel.UNLIMITED)
            val ingestion = async(Dispatchers.Default) { pipeline.run(packets.receiveAsFlow()) }
            val statuses =
                SubjectStatusMonitor(animals, storage.alerts, settings, clock)
                    .statuses
                    .stateIn(this + Dispatchers.Default, SharingStarted.Eagerly, emptyList())
            withTimeout(PATIENCE) { statuses.first { it.size == COLLARS.size } }

            val times =
                COLLARS.entries.mapIndexed { index, (collar, subject) ->
                    measureTime {
                        packets.send(MeshEvent.PositionReceived(Samples.fix(0, collar, packetId = index + 1L)))
                        withTimeout(PATIENCE) {
                            statuses.first { all -> all.any { it.subject.id == subject && it.position != null } }
                        }
                    }
                }
            val slow = times.sorted()[times.size * 95 / 100]
            assertTrue(slow < LIMIT, "95 of 100 positions should arrive in $LIMIT, and it was $slow")
            packets.close()
            ingestion.await()
            coroutineContext.cancelChildren()
        }

    private companion object {
        val COLLARS = (1..100).associate { NodeNum(1000L + it) to SubjectId("animal-$it") }
        val PATIENCE = 10.seconds

        /** Well under the requirement, because a phone is slower than a computer. */
        val LIMIT = 250.milliseconds
    }
}
