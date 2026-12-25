package org.pawtrace.core.domain.interval

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.device.OutOfSyncNotification
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class OutOfSyncWatchTest {
    private val nala = Samples.subject("Nala")
    private val worn = NodeNum(1)
    private val free = NodeNum(2)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val intervals = InMemoryIntervalRepository()
    private val notifier = FakeNotifier()

    private fun state(
        collar: NodeNum,
        status: IntervalStatus,
    ) = IntervalState(collar, IntervalProfile.NORMAL, TrackerIntervals(60, 30), requestedAt = Samples.START, status)
        .copy(failedAt = Samples.START.takeIf { status == IntervalStatus.DESYNCED })

    @Test
    fun `it says which collars did not go back, until they do`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            nodes.update(Node(worn, longName = "Collar 1"))
            nodes.update(Node(free, longName = "Collar 2"))
            nodes.assign(nala.id, worn, Samples.START)
            val animals =
                AnimalRecords(
                    subjects,
                    nodes,
                    InMemoryPositionRepository(nodes),
                    intervals,
                    InMemorySettingsRepository(),
                )
            backgroundScope.launch { OutOfSyncWatch(intervals, animals, nodes, notifier).run() }
            intervals.save(state(worn, IntervalStatus.RESTORING))
            runCurrent()
            assertEquals(emptyList(), notifier.outOfSync)
            listOf(worn, free).forEach { intervals.save(state(it, IntervalStatus.DESYNCED)) }
            runCurrent()
            val ofNala = OutOfSyncNotification(worn, nala.id, "Nala")
            assertEquals(setOf(ofNala, OutOfSyncNotification(free, null, "Collar 2")), notifier.outOfSync.toSet())
            intervals.save(state(free, IntervalStatus.CONFIRMED))
            runCurrent()
            assertEquals(listOf(ofNala), notifier.outOfSync)
        }
}
