package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandWait
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.CollarAccess
import org.pawtrace.core.domain.provisioning.CollarAccessControl
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Who can change a collar, from the screen of the phone to the collar and back (RF-EXP-05, RF-PRV-08). */
@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedAdministratorsTest {
    private val profile = DefaultProtocolProfile.value
    private val collar = NodeNum(1001)
    private val nodes = InMemoryNodeRepository()
    private val pins = nodePins()
    private val marta = Node(NodeNum(11), longName = "Marta", publicKey = PublicKey("bWFydGE="))
    private val luis = Node(NodeNum(12), longName = "Luis", publicKey = PublicKey("bHVpcw=="))

    private inner class Bench(
        private val scope: TestScope,
        val gateway: SimulatedMeshGateway,
        val control: CollarAccessControl,
    ) {
        suspend fun access(): CollarAccess = control.access(collar).first()

        /** What the phone knows once the collar has had time to answer. */
        suspend fun after(action: suspend CollarAccessControl.() -> Unit): CollarAccess {
            control.action()
            scope.advanceTimeBy(1.minutes)
            return access()
        }
    }

    private suspend fun TestScope.bench(isConnected: Boolean = true): Bench {
        val json =
            """
            {
              "id": "test", "seed": 1,
              "gateway": { "nodeNum": 1, "longName": "Gateway", "firmware": "2.7.0" },
              "user": { "start": [42.65, 0.51] },
              "nodes": [{ "nodeNum": 1001, "longName": "Nala" }],
              "commandResponses": { "writeConfig": { "probability": 1.0, "delaySec": [3, 3] } }
            }
            """
        val clock = Clock { Samples.START + testScheduler.currentTime.milliseconds }
        val logger = MaskingLogger(SecretMasker()) {}
        val settings = InMemorySettingsRepository()
        val commands = InMemoryCommandRepository()
        val positions = InMemoryPositionRepository(nodes)
        val gateway = SimulatedMeshGateway(backgroundScope, clock, ScenarioReader { json })
        val attribution = PositionAttribution(nodes, InMemoryOutingRepository(positions), groupChannel = { null })
        val pipeline = IngestionPipeline(positions, nodes, InMemoryTelemetryRepository(), attribution, settings, logger)
        val scheduler =
            CommandScheduler(
                gateway,
                commands,
                InMemoryIntervalRepository(),
                settings,
                clock,
                logger,
                profile,
                pins,
            )
        backgroundScope.launch { pipeline.run(gateway.events) }
        backgroundScope.launch { scheduler.run() }
        nodes.update(Node(collar))
        listOf(marta, luis).forEach { nodes.update(it) }
        if (isConnected) gateway.connect(GatewayTarget.Simulated("test"), profile).assertOk()
        runCurrent()
        return Bench(this, gateway, CollarAccessControl(nodes, commands, scheduler, gateway, profile))
    }

    private val CollarAccess.names get() = administrators?.map { it.name }

    @Test
    fun `the user sees who a collar obeys, and gives it to a friend and takes it back`() =
        runTest {
            val bench = bench()
            val unknown = bench.access()
            assertNull(unknown.administrators)
            assertFalse(unknown.canChange)

            val first = bench.after { ask(collar) }
            assertEquals(listOf("Gateway"), first.names)
            assertTrue(first.canChange && first.administrators!!.single().isMine)
            assertEquals(CommandStatus.ANSWERED, first.request?.record?.status)
            assertEquals(first.request?.record?.finishedAt, first.saidAt)
            assertEquals(listOf(marta, luis), first.candidates.sortedByDescending { it.longName }, "Not the collar")

            val shared = bench.after { add(collar, marta.publicKey!!) }
            assertEquals(listOf("Gateway", "Marta"), shared.names)
            assertEquals(listOf(luis), shared.candidates)
            assertEquals(listOf(false, true), shared.administrators!!.map(shared::canRemove), "Never its own one")

            assertEquals(listOf("Gateway"), bench.after { remove(collar, marta.publicKey!!) }.names)
        }

    @Test
    fun `there is room for three`() =
        runTest {
            val bench = bench()
            bench.after { add(collar, marta.publicKey!!) }
            val full = bench.after { add(collar, luis.publicKey!!) }
            assertTrue(full.isFull)
            val after = bench.after { add(collar, PublicKey("cGVwZQ==")) }
            assertEquals(listOf("Gateway", "Marta", "Luis"), after.names)
            assertEquals(AppError.AdministratorsFull.code, after.request?.record?.errorCode)
        }

    @Test
    fun `the collar of somebody else is not for this phone to change`() =
        runTest {
            val bench = bench()
            val owner = NodeContact(marta.num, NodeName("Marta", "M"), marta.publicKey!!)
            nodes.saveCollar(Samples.owned(collar, Samples.START).copy(owner = owner))
            val shared = bench.after { add(collar, marta.publicKey!!) }
            assertEquals(listOf(false, true), shared.administrators!!.map { it.isOwner })
            assertFalse(shared.canChange)

            // Its owner does not want it to obey this phone any more.
            val change = NodeConfiguration(administrators = setOf(marta.publicKey!!))
            bench.gateway.writeConfig(AdminTarget.Remote(collar), ConfigChangeSet(change)).assertOk()
            val refused = bench.after { ask(collar) }
            assertEquals(AppError.NotAuthorized.code, refused.request?.record?.errorCode)
            assertEquals(owner, refused.owner)
        }

    @Test
    fun `without its node, the phone waits`() =
        runTest {
            val bench = bench(isConnected = false)
            bench.control.ask(collar).assertOk()
            runCurrent()
            val access = bench.access()
            assertTrue(access.isBusy)
            assertEquals(CommandWait.NoGateway, access.request?.wait)
            assertNull(access.own)
        }

    @Test
    fun `the Bluetooth of a collar goes off and comes back by radio`() =
        runTest {
            val bench = bench()
            assertNull(bench.access().bluetooth)
            val asked = bench.after { askBluetooth(collar) }
            assertEquals(BluetoothState.OWN_PIN, asked.bluetooth)
            assertEquals(asked.request?.record?.finishedAt, asked.bluetoothSaidAt)
            assertNull(asked.saidAt, "It has not said whom it obeys")
            assertEquals(
                "604218",
                pins
                    .read(collar)
                    .assertOk()
                    ?.pin
                    ?.reveal(),
                "From now on the phone knows it",
            )

            assertEquals(BluetoothState.OFF, bench.after { turnBluetooth(collar, isOn = false) }.bluetooth)
            assertEquals(BluetoothState.OWN_PIN, bench.after { turnBluetooth(collar, isOn = true) }.bluetooth)
        }

    @Test
    fun `a collar with the PIN of the factory gets its own by radio`() =
        runTest {
            val bench = bench()
            val factory = BluetoothAccess.fixed(isOn = true, NodePin(profile.factoryPin), profile)
            val change = ConfigChangeSet(NodeConfiguration(bluetooth = factory))
            bench.gateway.connect(GatewayTarget.Simulated("test", collar), profile).assertOk()
            bench.gateway.writeConfig(AdminTarget.Local, change).assertOk()
            bench.gateway.connect(GatewayTarget.Simulated("test"), profile).assertOk()
            runCurrent()
            assertEquals(BluetoothState.FACTORY_PIN, bench.after { askBluetooth(collar) }.bluetooth)
            assertNull(pins.read(collar).assertOk())
            assertEquals(BluetoothState.OWN_PIN, bench.after { turnBluetooth(collar, isOn = true) }.bluetooth)
            assertTrue(
                pins
                    .read(collar)
                    .assertOk()!!
                    .pin
                    .reveal() != profile.factoryPin,
            )
        }
}

private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
