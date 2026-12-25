package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.activity.ActivityKeeper
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.activity.RouteBook
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.FakeTerrain
import org.pawtrace.core.testing.fake.InMemoryActivityRepository
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import kotlin.time.Instant

/** Nala and Luna, each one with a collar, and all that an outing looks at. */
internal class OutingBench {
    val clock = FakeClock(Samples.START)
    val subjects = InMemorySubjectRepository()
    val nodes = InMemoryNodeRepository()
    val positions = InMemoryPositionRepository(nodes)
    val outings = InMemoryOutingRepository(positions)
    val alerts = InMemoryAlertRepository()
    val telemetry = InMemoryTelemetryRepository()
    val settings = InMemorySettingsRepository()
    val regions = InMemoryMapRegionStore()
    val notifier = FakeNotifier()
    val phone = FakeLocationSource()
    val mesh = FakeMeshGateway()
    val locator = UserLocator(phone, mesh, positions, FakeBatterySaver(), settings, clock)
    val records = AnimalRecords(subjects, nodes, positions, InMemoryIntervalRepository(), settings)
    private val monitor = SubjectStatusMonitor(records, alerts, settings, clock)
    private val gateway = GatewayMonitor(mesh, telemetry, settings)

    val keeper = OutingKeeper(outings, settings, clock)
    val checks = OutingChecks(monitor, gateway, regions, locator, notifier, settings)
    val track = InMemoryUserTrackRepository(outings)
    val activities = InMemoryActivityRepository(outings)
    val terrain = FakeTerrain()
    val live = LiveActivity(outings, positions, track, subjects, terrain, settings, clock)
    val computer =
        ActivityKeeper(activities, positions, track, subjects, terrain, settings, MaskingLogger(SecretMasker()) {})
    val routes = RouteBook(outings, positions, track, subjects, terrain, settings, clock)
    val journal = OutingJournal(outings, subjects, activities, live, alerts, clock)

    val nala = Samples.subject("Nala")
    val luna = Samples.subject("Luna")
    val outing = Outing(OutingId("1"), "Ordesa", Samples.START, subjects = setOf(nala.id, luna.id))
    private var packets = 0L

    suspend fun setUp() =
        apply {
            subjects.saveSpecies(Samples.DOG)
            listOf(nala, luna).forEach {
                subjects.save(it)
                nodes.update(Node(collarOf(it), batteryPct = 80))
                nodes.assign(it.id, collarOf(it), Samples.START)
            }
        }

    fun collarOf(subject: Subject) = NodeNum(if (subject == nala) 1 else 2)

    /** The animal is now so far to the east of the start. */
    suspend fun hear(
        subject: Subject,
        toEastM: Double,
        change: (PositionFix) -> PositionFix = { it },
    ) {
        val now = clock.now()
        val fix =
            Samples
                .fix(minute = 0, collarOf(subject), subject.id, packetId = ++packets)
                .copy(altitudeM = 1_650, pdop = 1.8, satellitesInView = 9)
        val place = Geodesy.destination(Samples.PLACE, EAST_DEG, toEastM)
        val active = outings.active.first()?.takeIf { subject.id in it.subjects }
        positions.ingest(change(fix.copy(position = place, fixTime = now, rxTime = now, outingId = active?.id)))
    }

    /** The user was there at that moment, and the app stored it. */
    suspend fun walk(
        toEastM: Double,
        time: Instant = clock.now(),
    ) = track.add(
        UserTrackPoint(outing.id, UserLocation(Geodesy.destination(Samples.PLACE, EAST_DEG, toEastM), time)),
    )

    /** The user is at the start. */
    suspend fun locate() = phone.deliver(UserLocation(Samples.PLACE, clock.now()))

    fun connect() {
        mesh.connectionState.value = ConnectionState.Ready(TARGET, GatewayInfo(GATEWAY, "2.7.0"))
    }

    companion object {
        val TARGET = GatewayTarget.Simulated("walk")
        val GATEWAY = NodeNum(9)
        private const val EAST_DEG = 90.0
    }
}
