package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionPolicyTest {
    private val pocket =
        Gateway(GatewayId("1"), "Pocket", GatewayTarget.Ble("24:6F:28:AA:BB:CC"), isDefault = true)
    private val house = Gateway(GatewayId("2"), "House", GatewayTarget.Tcp("192.168.1.20", 4403))
    private val outing = Outing(OutingId("1"), "Morning", Samples.START)

    private val gateway = FakeMeshGateway()
    private val gateways = InMemoryGatewayRepository(pocket, house)
    private val outings = InMemoryOutingRepository()
    private val intervals = InMemoryIntervalRepository()
    private val settings = InMemorySettingsRepository()
    private val isVisible = MutableStateFlow(true)
    private val choice = ConnectionChoice()
    private val policy = policyWith(choice)

    private fun policyWith(choice: ConnectionChoice) =
        ConnectionPolicy(gateway, choice, gateways, outings, intervals, settings, DefaultProtocolProfile.value)

    private fun TestScope.connectedTo(): GatewayTarget? {
        runCurrent()
        return (gateway.connectionState.value as? ConnectionState.Active)?.target
    }

    private fun TestScope.start() = backgroundScope.launch { policy.run(isVisible) }

    @Test
    fun `it connects to the default gateway without asking`() =
        runTest {
            start()
            assertEquals(pocket.target, connectedTo())
            gateways.save(house.copy(isDefault = true))
            assertEquals(house.target, connectedTo())
        }

    @Test
    fun `the user can choose another gateway, try again, and disconnect`() =
        runTest {
            start()
            choice.connect(house.id)
            assertEquals(house.target, connectedTo())
            // As if the connection had failed for something that the user has just solved.
            gateway.connectionState.value = ConnectionState.Failed(ConnectionFailure.WRONG_PIN)
            choice.connect(house.id)
            assertEquals(house.target, connectedTo())
            choice.disconnect()
            assertEquals(null, connectedTo())
            assertFalse(policy.worksInBackground.first())
        }

    @Test
    fun `without the chosen gateway it goes back to the default one`() =
        runTest {
            start()
            choice.connect(house.id)
            assertEquals(house.target, connectedTo())
            gateways.forget(house.id)
            assertEquals(pocket.target, connectedTo())
        }

    @Test
    fun `outside an outing it is only connected while the user sees the app`() =
        runTest {
            start()
            assertEquals(pocket.target, connectedTo())
            assertFalse(policy.worksInBackground.first())
            isVisible.value = false
            assertEquals(null, connectedTo())
            isVisible.value = true
            assertEquals(pocket.target, connectedTo())
        }

    @Test
    fun `during an outing it stays connected`() =
        runTest {
            outings.start(outing)
            start()
            isVisible.value = false
            assertEquals(pocket.target, connectedTo())
            assertTrue(policy.worksInBackground.first())
            outings.finish(outing.id, Samples.START + 2.hours)
            assertEquals(null, connectedTo())
        }

    /** The user locks the phone as soon as the animal is home, and its collar still has to go back. */
    @Test
    fun `it stays connected until the collars have their own intervals, or the app gives up`() =
        runTest {
            outings.start(outing)
            start()
            isVisible.value = false
            val own = TrackerIntervals(60, 30)
            val fast =
                IntervalState(
                    NodeNum(1),
                    IntervalProfile.OUTING,
                    TrackerIntervals(30, 15),
                    Samples.START,
                    IntervalStatus.CONFIRMED,
                    own,
                )
            intervals.save(fast)
            outings.finish(outing.id, Samples.START + 2.hours)
            assertEquals(pocket.target, connectedTo())
            val goingBack =
                fast.copy(profile = IntervalProfile.NORMAL, requested = own, status = IntervalStatus.RESTORING)
            intervals.save(goingBack)
            assertEquals(pocket.target, connectedTo())
            intervals.save(goingBack.copy(status = IntervalStatus.CONFIRMED))
            assertEquals(null, connectedTo())
            intervals.save(goingBack.copy(failedAt = Samples.START + 3.hours))
            assertFalse(policy.worksInBackground.first())
        }

    @Test
    fun `a node that the user sets up takes the place of the gateway for a while`() =
        runTest {
            val collar = GatewayTarget.Ble("24:6F:28:00:00:01")
            outings.start(outing.copy(gatewayId = pocket.id))
            start()
            choice.visit(collar)
            assertEquals(collar, connectedTo())
            assertIs<ConnectionState.SettingUp>(gateway.connectionState.value)
            assertEquals(pocket.id, outings.active.first()?.gatewayId)
            choice.endVisit()
            assertEquals(pocket.target, connectedTo())
            assertIs<ConnectionState.Ready>(gateway.connectionState.value)
        }

    /** To write the PIN, the user leaves the app for a moment. */
    @Test
    fun `a node that is being set up stays connected in the background`() =
        runTest {
            start()
            choice.visit(house.target)
            isVisible.value = false
            assertEquals(house.target, connectedTo())
            choice.endVisit()
            assertEquals(null, connectedTo())
        }

    /** S8-T04. */
    @Test
    fun `an outing goes on with its gateway when the process dies`() =
        runTest {
            outings.start(outing)
            val first = start()
            choice.connect(house.id)
            assertEquals(house.target, connectedTo())
            assertEquals(house.id, outings.active.first()?.gatewayId)
            first.cancelAndJoin()

            val reborn = ConnectionChoice()
            val next = policyWith(reborn)
            backgroundScope.launch { next.run(isVisible) }
            assertEquals(house.target, connectedTo())
            // The user is the one who decides.
            reborn.connect(pocket.id)
            assertEquals(pocket.target, connectedTo())
            assertEquals(pocket.id, outings.active.first()?.gatewayId)
        }

    @Test
    fun `a new outing takes the gateway in use`() =
        runTest {
            start()
            choice.connect(house.id)
            connectedTo()
            outings.start(outing)
            assertEquals(house.target, connectedTo())
            assertEquals(house.id, outings.active.first()?.gatewayId)
        }

    @Test
    fun `the user can keep the connection always`() =
        runTest {
            settings.set(Defaults.CONN_KEEP_SERVICE_OUTSIDE_OUTINGS, true)
            isVisible.value = false
            start()
            assertEquals(pocket.target, connectedTo())
            assertTrue(policy.worksInBackground.first())
        }

    @Test
    fun `without a gateway there is nothing to keep`() =
        runTest {
            outings.start(outing)
            start()
            gateways.forget(pocket.id)
            gateways.forget(house.id)
            assertEquals(null, connectedTo())
            assertFalse(policy.worksInBackground.first())
        }

    @Test
    fun `without permission to work in the background it waits for the user`() =
        runTest {
            outings.start(outing)
            isVisible.value = false
            val isAllowed = MutableStateFlow(false)
            backgroundScope.launch { policy.run(isVisible, isAllowed) }
            assertEquals(null, connectedTo())
            isVisible.value = true
            assertEquals(pocket.target, connectedTo())
            isAllowed.value = true
            isVisible.value = false
            assertEquals(pocket.target, connectedTo())
        }

    @Test
    fun `it disconnects when it ends`() =
        runTest {
            val running = start()
            assertEquals(pocket.target, connectedTo())
            running.cancelAndJoin()
            assertEquals(null, connectedTo())
        }
}
