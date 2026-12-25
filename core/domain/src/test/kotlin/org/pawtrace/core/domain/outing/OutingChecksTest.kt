package org.pawtrace.core.domain.outing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.LastPosition
import org.pawtrace.core.geo.boundsAround
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The checklist says how things really are (RF-SAL-01). */
@OptIn(ExperimentalCoroutinesApi::class)
class OutingChecksTest {
    private class Watcher(
        private val scope: TestScope,
        private val bench: OutingBench,
    ) {
        private val seen = MutableStateFlow<Checklist?>(null)

        init {
            scope.backgroundScope.launch { bench.checks.checklist.collect { seen.value = it } }
        }

        suspend fun list(): Checklist {
            scope.runCurrent()
            return seen.filterNotNull().first()
        }

        suspend fun nala(): AnimalCheck = list().animals.single { it.status.subject.id == bench.nala.id }

        suspend fun lastValid(): LastPosition? = nala().status.tracker?.validFix
    }

    private fun check(test: suspend OutingBench.(Watcher) -> Unit) =
        runTest {
            val bench = OutingBench().setUp()
            bench.test(Watcher(this, bench))
        }

    private fun region(
        bounds: BoundingBox = boundsAround(Samples.PLACE, 5_000.0),
        kind: MapSourceKind = MapSourceKind.VECTOR,
        filePath: String? = "/maps/1",
    ) = OfflineRegion(
        RegionId("1"),
        MapSourceId("basemap"),
        MapLook(kind, "© OpenStreetMap"),
        "Ordesa",
        bounds,
        minZoom = 0,
        maxZoom = 14,
        RegionStatus.COMPLETED,
        filePath,
    )

    @Test
    fun `the gateway is green when it is connected, and yellow if its battery is low`() =
        check { watcher ->
            assertEquals(CheckLight.RED, watcher.list().gateway.light)
            mesh.connectionState.value = ConnectionState.Connecting(OutingBench.TARGET)
            assertEquals(CheckLight.YELLOW, watcher.list().gateway.light)
            mesh.connectionState.value = ConnectionState.Reconnecting(OutingBench.TARGET, attempt = 3)
            assertEquals(CheckLight.RED, watcher.list().gateway.light)
            mesh.connectionState.value = ConnectionState.Failed(ConnectionFailure.BLUETOOTH_OFF)
            assertEquals(CheckLight.RED, watcher.list().gateway.light)
            mesh.connectionState.value =
                ConnectionState.Incompatible(
                    OutingBench.TARGET,
                    GatewayInfo(OutingBench.GATEWAY, "2.7.0"),
                    setOf(GatewayProblem.REGION_NOT_SET),
                )
            assertEquals(CheckLight.RED, watcher.list().gateway.light)

            connect()
            assertEquals(CheckLight.GREEN, watcher.list().gateway.light)
            telemetry.add(Telemetry(OutingBench.GATEWAY, clock.now(), batteryPct = 15))
            assertEquals(CheckLight.YELLOW, watcher.list().gateway.light)
        }

    @Test
    fun `it says which collars will be faster, and which ones can not`() =
        check { watcher ->
            assertEquals(OutingModeCheck(isOn = false, 30.seconds), watcher.nala().outingMode)
            subjects.save(nala.copy(overrides = SubjectOverrides(outingModeEnabled = true)))
            val info = GatewayInfo(OutingBench.GATEWAY, "2.7.0", publicChannels = setOf(0))
            mesh.connectionState.value = ConnectionState.Ready(OutingBench.TARGET, info)
            assertEquals(OutingModeCheck(isOn = true, 30.seconds, isChannelPublic = true), watcher.nala().outingMode)
            nodes.unassign(collarOf(nala), clock.now())
            assertNull(watcher.nala().outingMode)
        }

    /** RF-PRV-05. */
    @Test
    fun `it says what the positions of a collar should bring`() =
        check { watcher ->
            assertEquals(emptySet(), watcher.nala().missingDetails)
            hear(nala, 0.0) { it.copy(pdop = null, satellitesInView = null) }
            assertEquals(setOf(PositionFlag.DOP, PositionFlag.SATINVIEW), watcher.nala().missingDetails)
            assertEquals(CheckLight.YELLOW, watcher.nala().light)
            settings.set(Defaults.TPL_TRACKER_POSITION_FLAGS, setOf(PositionFlag.ALTITUDE))
            assertEquals(emptySet(), watcher.nala().missingDetails, "The user does not want them")
        }

    @Test
    fun `an animal is green with a collar that has just said where it is`() =
        check { watcher ->
            assertEquals(GpsCheck.SILENT, watcher.nala().gps)
            hear(nala, 0.0)
            assertEquals(GpsCheck.READY, watcher.nala().gps)
            assertEquals(CheckLight.GREEN, watcher.nala().light)
            clock.advanceBy(3.minutes)
            hear(luna, 0.0)
            assertEquals(GpsCheck.DELAYED, watcher.nala().gps)
            clock.advanceBy(1.hours)
            hear(luna, 0.0)
            assertEquals(GpsCheck.SILENT, watcher.nala().gps)
            assertEquals(CheckLight.RED, watcher.nala().light)

            hear(nala, 0.0)
            nodes.unassign(collarOf(nala), clock.now())
            assertEquals(GpsCheck.NO_TRACKER, watcher.nala().gps)
        }

    @Test
    fun `a collar that speaks without a position has no GPS fix`() =
        check { watcher ->
            nodes.update(Node(collarOf(nala), lastHeardAt = clock.now()))
            assertEquals(GpsCheck.NO_FIX, watcher.nala().gps)
            assertEquals(CheckLight.RED, watcher.nala().light)
            assertNull(watcher.lastValid())

            // It repeats its last position, with the time that it had.
            hear(nala, 0.0)
            val before = clock.now()
            clock.advanceBy(2.hours)
            hear(nala, 0.0) { it.copy(fixTime = before) }
            assertEquals(GpsCheck.NO_FIX, watcher.nala().gps)
            assertEquals(2.hours, watcher.lastValid()?.age)

            hear(nala, 0.0)
            assertEquals(GpsCheck.READY, watcher.nala().gps)
        }

    @Test
    fun `a position with a large error is not a GPS fix`() =
        check { watcher ->
            hear(nala, 0.0)
            clock.advanceBy(1.hours)
            // An error of 500 metres.
            hear(nala, 300.0) { it.copy(pdop = 100.0) }
            assertEquals(GpsCheck.NO_FIX, watcher.nala().gps)
            assertEquals(1.hours, watcher.lastValid()?.age)
            assertEquals(Freshness.LIVE, watcher.nala().status.freshness)

            clock.advanceBy(1.minutes)
            hear(nala, 0.0) { it.copy(pdop = 1.5) }
            assertEquals(GpsCheck.READY, watcher.nala().gps)
        }

    @Test
    fun `a collar with another key is not to be trusted`() =
        check { watcher ->
            nodes.update(Node(collarOf(nala), publicKey = PublicKey("b2xk")))
            hear(nala, 0.0)
            assertEquals(GpsCheck.READY, watcher.nala().gps)
            nodes.update(Node(collarOf(nala), publicKey = PublicKey("bmV3")))
            assertEquals(GpsCheck.SUSPECT, watcher.nala().gps)
        }

    @Test
    fun `the battery of each collar counts`() =
        check { watcher ->
            hear(nala, 0.0)
            assertEquals(CheckLight.GREEN, watcher.nala().batteryLight)
            nodes.update(Node(collarOf(nala), batteryPct = 20))
            assertEquals(CheckLight.RED, watcher.nala().batteryLight)
            assertEquals(CheckLight.RED, watcher.nala().light)
            // A new collar that has not said it yet.
            nodes.update(Node(NodeNum(3)))
            nodes.assign(nala.id, NodeNum(3), clock.now())
            assertEquals(CheckLight.YELLOW, watcher.nala().batteryLight)
        }

    @Test
    fun `the map has to be of this place`() =
        check { watcher ->
            assertEquals(MapCoverage.NONE, watcher.list().map.coverage)
            regions.save(region(filePath = null))
            assertEquals(MapCoverage.NONE, watcher.list().map.coverage)
            regions.save(region(kind = MapSourceKind.ELEVATION))
            assertEquals(MapCoverage.NONE, watcher.list().map.coverage)
            regions.save(region(BoundingBox.WORLD))
            assertEquals(MapCoverage.NONE, watcher.list().map.coverage)

            regions.save(region())
            assertEquals(MapCoverage.UNKNOWN_PLACE, watcher.list().map.coverage)
            // Before leaving, the animals are with the user.
            hear(nala, 0.0)
            assertEquals(MapCoverage.HERE, watcher.list().map.coverage)
            regions.save(region(boundsAround(LatLonE7.ofDegrees(40.0, -3.0), 5_000.0)))
            locate()
            assertEquals(MapCoverage.ELSEWHERE, watcher.list().map.coverage)
            assertEquals(CheckLight.YELLOW, watcher.list().map.light)
        }

    @Test
    fun `the phone needs to know where the user is`() =
        check { watcher ->
            assertEquals(CheckLight.GREEN, watcher.list().location.light)
            phone.availability.value = LocationAvailability.NO_PERMISSION
            assertEquals(CheckLight.RED, watcher.list().location.light)
            phone.availability.value = LocationAvailability.TURNED_OFF
            assertEquals(CheckLight.RED, watcher.list().location.light)
        }

    @Test
    fun `the notifications are read again when the user comes back`() =
        check { watcher ->
            assertEquals(CheckLight.GREEN, watcher.list().notifications.light)
            notifier.allowed = false
            assertEquals(
                CheckLight.RED,
                checks.checklist
                    .first()
                    .notifications.light,
            )
            // The user does not want to hear from the ones that ask for nothing.
            val quiet = NotificationAccess(blocked = setOf(Severity.INFO))
            assertEquals(CheckLight.GREEN, NotificationCheck(quiet).light)
        }

    @Test
    fun `an animal that stays at home does not count`() =
        check { watcher ->
            connect()
            regions.save(region())
            hear(nala, 0.0)
            val list = watcher.list()
            assertEquals(CheckLight.GREEN, list.lightFor(setOf(nala.id)))
            assertEquals(CheckLight.RED, list.lightFor(setOf(nala.id, luna.id)))
            assertEquals(CheckLight.GREEN, list.lightFor(emptySet()))
        }
}
