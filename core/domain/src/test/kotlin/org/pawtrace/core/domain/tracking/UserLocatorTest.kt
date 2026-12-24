package org.pawtrace.core.domain.tracking

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.GatewayGpsUse
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class UserLocatorTest {
    private val clock = FakeClock(Samples.START)
    private val phone = FakeLocationSource()
    private val mesh = FakeMeshGateway()
    private val positions = InMemoryPositionRepository()
    private val saver = FakeBatterySaver()
    private val settings = InMemorySettingsRepository()
    private val locator = UserLocator(phone, mesh, positions, saver, settings, clock)

    private val target = GatewayTarget.Simulated("walk")
    private val node = GatewayInfo(NodeNum(9), "2.7.0", hasGps = true)
    private val here = LatLonE7(1, 1)
    private val there = LatLonE7(2, 2)
    private var packets = 0L

    /** What the locator says while someone listens. */
    private inner class Listener(
        private val scope: TestScope,
        private val turbine: ReceiveTurbine<UserWhereabouts>,
    ) {
        fun now(): UserWhereabouts {
            scope.runCurrent()
            return turbine.expectMostRecentItem()
        }

        fun pass(time: Duration) {
            clock.advanceBy(time)
            scope.advanceTimeBy(time)
            scope.runCurrent()
        }
    }

    private fun listen(check: suspend Listener.() -> Unit) =
        runTest {
            locator.whereabouts(LocationUse.MAP).test {
                Listener(this@runTest, this).check()
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun connect(info: GatewayInfo = node) {
        mesh.connectionState.value = ConnectionState.Ready(target, info)
    }

    private suspend fun nodeAt(place: LatLonE7) =
        positions.ingest(
            Samples.fix(0, node = node.nodeNum, packetId = ++packets).copy(
                position = place,
                fixTime = clock.now(),
                pdop = 2.0,
                altitudeM = 1_200,
            ),
        )

    private suspend fun phoneAt(place: LatLonE7) = phone.deliver(UserLocation(place, clock.now(), accuracyM = 4.0))

    @Test
    fun `the phone knows it, and an old place is not the place of the user`() =
        listen {
            assertEquals(UserWhereabouts(LocationAvailability.AVAILABLE), now())
            phoneAt(here)
            val location = UserLocation(here, Samples.START, accuracyM = 4.0)
            assertEquals(UserPlace(location, UserPlaceSource.PHONE, Duration.ZERO), now().place)
            pass(120.seconds)
            assertEquals(120.seconds, now().place?.age)
            pass(10.seconds)
            assertNull(now().place)
        }

    @Test
    fun `without a phone position, that of the node is used, and it says so`() =
        listen {
            phone.availability.value = LocationAvailability.NO_PERMISSION
            connect()
            nodeAt(there)
            pass(30.seconds)
            // The error is that of the GPS of the node, as in the animals.
            val location = UserLocation(there, Samples.START, accuracyM = 10.0, altitudeM = 1_200.0)
            val place = UserPlace(location, UserPlaceSource.GATEWAY, 30.seconds)
            assertEquals(UserWhereabouts(LocationAvailability.NO_PERMISSION, place), now())
            pass(100.seconds)
            assertNull(now().place)
        }

    @Test
    fun `the phone comes first, and the node covers its silences`() =
        listen {
            connect()
            nodeAt(there)
            // The GPS of the phone needs a while to start.
            assertEquals(UserPlaceSource.GATEWAY, now().place?.source)
            phoneAt(here)
            assertEquals(here, now().place?.location?.position)
            pass(121.seconds)
            nodeAt(there)
            assertEquals(UserPlaceSource.GATEWAY, now().place?.source)
        }

    @Test
    fun `to save battery, the phone rests while the node knows it`() =
        listen {
            connect()
            nodeAt(there)
            runPhone(isOn = true)
            saver.isOn.value = true
            assertEquals(UserPlaceSource.GATEWAY, now().place?.source)
            runPhone(isOn = false)
            // The node says nothing new, so the phone wakes up.
            pass(130.seconds)
            runPhone(isOn = true)
            phoneAt(here)
            assertEquals(UserPlaceSource.PHONE, now().place?.source)
        }

    private fun Listener.runPhone(isOn: Boolean) {
        pass(Duration.ZERO)
        if (isOn) assertTrue(phone.isOn) else assertFalse(phone.isOn)
    }

    @Test
    fun `the user chooses when to use the node`() =
        listen {
            connect()
            nodeAt(there)
            settings.set(Defaults.LOC_USE_GATEWAY_GPS, GatewayGpsUse.ALWAYS)
            assertEquals(UserPlaceSource.GATEWAY, now().place?.source)
            runPhone(isOn = false)
            settings.set(Defaults.LOC_USE_GATEWAY_GPS, GatewayGpsUse.NEVER)
            assertNull(now().place)
            runPhone(isOn = true)
        }

    @Test
    fun `a node with a fixed position does not go with the user`() =
        listen {
            connect(node.copy(hasGps = false))
            nodeAt(there)
            assertNull(now().place)
        }

    @Test
    fun `a cut of the connection does not make its position wrong`() =
        listen {
            connect()
            nodeAt(there)
            mesh.connectionState.value = ConnectionState.Reconnecting(target, attempt = 1)
            pass(20.seconds)
            assertEquals(20.seconds, now().place?.age)
        }
}
