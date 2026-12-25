package org.pawtrace.feature.outings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.outing.OutingChecks
import org.pawtrace.core.domain.outing.OutingJournal
import org.pawtrace.core.domain.outing.OutingKeeper
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.SearchBench

/** Nala wears a collar, and Bimba does not. */
internal class Bench {
    val clock = FakeClock(Samples.START)
    val subjects = InMemorySubjectRepository()
    val nodes = InMemoryNodeRepository()
    val positions = InMemoryPositionRepository(nodes)
    val outings = InMemoryOutingRepository(positions)
    val alerts = InMemoryAlertRepository()
    val settings = InMemorySettingsRepository()
    val notifier = FakeNotifier()
    val phone = FakeLocationSource()
    val mesh = FakeMeshGateway()
    private val locator = UserLocator(phone, mesh, positions, FakeBatterySaver(), settings, clock)
    private val search = SearchBench(subjects, nodes, positions, mesh, settings, clock)
    private val monitor = SubjectStatusMonitor(search.animals, alerts, settings, clock)
    private val gateway = GatewayMonitor(mesh, InMemoryTelemetryRepository(), settings)

    val outingMode = outingModeOf(subjects)
    val keeper = OutingKeeper(outings, settings, clock)
    val checks = OutingChecks(monitor, gateway, InMemoryMapRegionStore(), locator, notifier, settings)
    val journal = OutingJournal(outings, subjects, positions, alerts, settings, clock)

    val nala = Samples.subject("Nala")
    val bimba = Samples.subject("Bimba")

    init {
        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            subjects.save(bimba)
            nodes.update(Node(COLLAR, batteryPct = 80))
            nodes.assign(nala.id, COLLAR, Samples.START)
        }
    }

    fun outingModeOf(subjects: SubjectRepository) = OutingMode(subjects, nodes, search.keeper, search.costs, settings)

    /** Nala sends where she is each minute, always from the same place. */
    fun hearNala(
        times: Int = 1,
        outing: OutingId? = null,
    ) = runBlocking {
        repeat(times) { minute ->
            positions.ingest(Samples.fix(minute, COLLAR, nala.id, packetId = minute + 1L).copy(outingId = outing))
        }
    }

    fun connect(publicChannels: Set<Int> = emptySet()) {
        val info = GatewayInfo(GATEWAY, "2.7.0", publicChannels = publicChannels)
        mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
    }

    fun active(): Outing? = runBlocking { outings.active.first() }

    fun all(): List<Outing> = runBlocking { outings.outings.first() }

    private companion object {
        val COLLAR = NodeNum(1)
        val GATEWAY = NodeNum(9)
    }
}
