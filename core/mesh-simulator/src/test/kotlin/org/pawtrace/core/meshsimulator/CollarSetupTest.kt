package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.provisioning.CollarProblem
import org.pawtrace.core.domain.provisioning.CollarSetup
import org.pawtrace.core.domain.provisioning.CollarStep
import org.pawtrace.core.domain.provisioning.CopyKeeper
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.MeshCheck
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.provisioning.NodeSnapshot
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.Readiness
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.provisioning.SetupReadiness
import org.pawtrace.core.domain.provisioning.isNew
import org.pawtrace.core.domain.provisioning.networkOf
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.settings.NodeBluetooth
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.domain.tracking.ConnectionPolicy
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryCollarCopyRepository
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The whole way of a collar out of the box, from the node of the user to the mesh (UJ-02). */
@OptIn(ExperimentalCoroutinesApi::class)
class CollarSetupTest {
    private val home = GatewayTarget.Simulated("test")
    private val collar = NodeNum(1002)
    private val profile = DefaultProtocolProfile.value

    /** That of the template. */
    private val pace =
        TrackerIntervals(
            Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS.default,
            Defaults.TPL_TRACKER_GPS_UPDATE_INTERVAL_SECS.default,
        )
    private val masker = SecretMasker()
    private val logs = mutableListOf<String>()
    private val logger = MaskingLogger(masker) { logs += it.toString() }
    private val settings = InMemorySettingsRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository(positions)
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val copies = InMemoryCollarCopyRepository()
    private val pins = nodePins(masker = masker)
    private val groups = GroupChannels(InMemorySecretStore(), masker, profile)

    private class Bench(
        val gateway: SimulatedMeshGateway,
        val setup: NodeSetup,
        val readiness: SetupReadiness,
        val collars: CollarSetup,
        val scheduler: CommandScheduler,
    )

    /** The same pieces as in the app. The node of the user is as it came from the shop, but for its region. */
    private suspend fun TestScope.bench(
        events: String = "",
        positionAnswers: Double = 1.0,
        orderAnswers: Double = 1.0,
    ): Bench {
        val json =
            """
            {
              "id": "test", "seed": 1,
              "gateway": { "nodeNum": 1, "longName": "Gateway", "firmware": "2.7.0", "publicChannels": [0] },
              "user": { "start": [42.65, 0.51] },
              "nodes": [
                { "nodeNum": 1001, "longName": "Nala" },
                { "nodeNum": 1002, "longName": "Meshtastic 03ea", "isNew": true, "events": [$events] }
              ],
              "commandResponses": {
                "requestPosition": { "probability": $positionAnswers, "delaySec": [3, 3] },
                "writeConfig": { "probability": $orderAnswers, "delaySec": [3, 3] }
              }
            }
            """
        val clock = Clock { Samples.START + testScheduler.currentTime.milliseconds }
        val gateway = SimulatedMeshGateway(backgroundScope, clock, ScenarioReader { json })
        val attribution = PositionAttribution(nodes, outings, groupChannel = { null })
        val pipeline = IngestionPipeline(positions, nodes, InMemoryTelemetryRepository(), attribution, settings, logger)
        val scheduler = CommandScheduler(gateway, commands, intervals, settings, clock, logger, profile, pins)
        val choice = ConnectionChoice()
        val saved = InMemoryGatewayRepository(Gateway(GatewayId("1"), "Mine", home, isDefault = true))
        val policy = ConnectionPolicy(gateway, choice, saved, outings, intervals, settings, profile)
        backgroundScope.launch { pipeline.run(gateway.events) }
        backgroundScope.launch { CopyKeeper(copies, clock, logger).run(gateway.events) }
        backgroundScope.launch { scheduler.run() }
        backgroundScope.launch { policy.run(isVisible = MutableStateFlow(true)) }
        runCurrent()
        val setup = NodeSetup(gateway, JsonHardwareRegistry(), profile, pins)
        val check = MeshCheck(nodes, positions, commands, scheduler, settings)
        return Bench(
            gateway,
            setup,
            SetupReadiness(gateway, setup, groups, outings, settings),
            CollarSetup(gateway, choice, setup, check, nodes, copies, settings, clock, profile),
            scheduler,
        )
    }

    /** Puts the node of the user in the network of the group. */
    private suspend fun TestScope.prepare(bench: Bench): Readiness.Ready {
        assertEquals(Readiness.NoGroup, bench.readiness.check())
        val group = groups.create("Animals").assertOk()
        val missing = assertIs<Readiness.GatewayFirst>(bench.readiness.check()).differences.map { it.field }
        assertTrue(NodeField.MAIN_CHANNEL in missing)
        bench.gateway
            .writeConfig(AdminTarget.Local, ConfigChangeSet(settings.settings.first().networkOf(group)))
            .assertOk()
        advanceTimeBy(20.seconds)
        return assertIs<Readiness.Ready>(bench.readiness.check())
    }

    private suspend fun Bench.meetCollar(): NodeSnapshot {
        val found =
            gateway
                .search(profile)
                .first()
                .assertOk()
                // Also after a reset, because it is how the firmware calls a node with this number.
                .first { it.name == "Meshtastic 03ea" }
        return collars.visit(found.target).assertOk()
    }

    private suspend fun TestScope.setUp(
        bench: Bench,
        ready: Readiness.Ready,
        copy: CollarCopy? = null,
    ): List<CollarStep> {
        val snapshot = bench.meetCollar()
        val plan = bench.collars.plan(snapshot, ready, bench.collars.nameOf("Luna"), settings.settings.first(), copy)
        assertEquals(emptySet(), plan.limits)
        val steps = mutableListOf<CollarStep>()
        val writing = launch { bench.collars.write(snapshot, plan.values, ready.gateway, copy).toList(steps) }
        advanceTimeBy(10.minutes)
        assertTrue(writing.isCompleted)
        return steps
    }

    private fun List<CollarStep>.last() = assertIs<CollarStep.Checking>(this[lastIndex]).check

    @ParameterizedTest
    @EnumSource
    fun `a new collar ends in the mesh of the group, in both network modes`(mode: NetworkMode) =
        runTest {
            settings.set(Defaults.PRV_NETWORK_MODE, mode)
            val bench = bench()
            val ready = prepare(bench)
            val steps = setUp(bench, ready)

            val before = steps.takeWhile { it !is CollarStep.Checking }
            assertEquals(listOf(CollarStep.Writing, CollarStep.Restarting, CollarStep.Returning()), before)
            assertTrue(steps.last().isComplete, steps.last().toString())
            assertEquals(1, assertIs<ConnectionState.Ready>(bench.gateway.connectionState.value).gateway.nodeNum.value)

            // The collar is as the group, with its own name, and it has what a T1000-E can say.
            val known = nodes.nodes.first().single { it.num == collar }
            assertEquals("Luna", known.longName)
            assertNotNull(known.publicKey)
            val owned = nodes.collars.first().single()
            assertEquals(Triple(collar, ready.gateway.contact, pace), Triple(owned.node, owned.owner, owned.intervals))
            val fix = assertNotNull(steps.last().position)
            assertNotNull(fix.altitudeM)
            assertEquals(32, fix.precisionBits)
        }

    @Test
    fun `the collar gets the region, the network and the administrator of the node of the user`() =
        runTest {
            val bench = bench()
            val ready = prepare(bench)
            val snapshot = bench.meetCollar()
            assertEquals(null, snapshot.configuration.region)
            val values = bench.collars.plan(snapshot, ready, NodeName("Luna", "Luna"), settings.settings.first()).values
            assertEquals("EU_868", values.region)
            assertEquals(setOf(assertNotNull(ready.gateway.contact).publicKey), values.administrators)
            assertEquals(ready.group.name to 32, values.mainChannel?.let { it.name to it.positionPrecisionBits })
            // Nothing is written until the user accepts it.
            assertEquals(
                null,
                bench.setup
                    .read()
                    .assertOk()
                    .configuration.region,
            )
            bench.collars.leave()
            advanceTimeBy(5.seconds)
            assertEquals(ready.gateway, assertIs<ConnectionState.Ready>(bench.gateway.connectionState.value).gateway)
        }

    @Test
    fun `a collar that obeys but does not say where it is`() =
        runTest {
            settings.set(Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS, 86_400)
            val bench = bench(positionAnswers = 0.0)
            val ready = prepare(bench)
            assertEquals(CollarProblem.NO_POSITION, setUp(bench, ready).last().problem)
        }

    @Test
    fun `a collar that goes out of reach is not heard, and it can be looked for again`() =
        runTest {
            val bench = bench(events = """{ "type": "signal_loss", "atSec": 0, "durationSec": 400 }""")
            val ready = prepare(bench)
            val steps = setUp(bench, ready)
            assertEquals(CollarProblem.NOT_HEARD, steps.last().problem)

            val again = mutableListOf<CollarStep>()
            backgroundScope.launch { bench.collars.lookFor(collar).toList(again) }
            advanceTimeBy(3.minutes)
            assertTrue(again.last().isComplete)
        }

    @Test
    fun `a collar that does not obey is not finished`() =
        runTest {
            val bench = bench(orderAnswers = 0.0)
            val ready = prepare(bench)
            assertEquals(CollarProblem.NO_ORDERS, setUp(bench, ready).last().problem)
        }

    @Test
    fun `a name has to fit in the node, and the short one does not cut a character`() =
        runTest {
            val collars = bench().collars
            assertEquals(NodeName("Luna", "Luna"), collars.nameOf(" Luna "))
            assertEquals(NodeName("Pequeña", "Pequ"), collars.nameOf("Pequeña"))
            assertEquals(NodeName("Ñoño", "Ño"), collars.nameOf("Ñoño"))
            assertEquals("\uD83D\uDC36", collars.nameOf("\uD83D\uDC36\uD83D\uDC36")?.short)
            assertEquals(null, collars.nameOf("  "))
            assertEquals(null, collars.nameOf("a".repeat(40)))
        }

    @Test
    fun `during an outing the gateway does not leave the animals`() =
        runTest {
            val bench = bench()
            prepare(bench)
            outings.start(Outing(OutingId("1"), "Morning", Samples.START))
            assertEquals(Readiness.OutingInProgress, bench.readiness.check())
        }

    /** RF-PRV-08. */
    @Test
    fun `no node of the group keeps the PIN of the factory, and the phone knows that of each one`() =
        runTest {
            val bench = bench()
            assertEquals(BluetoothState.FACTORY_PIN, bench.bluetooth().state)
            val before = bench.setup.read().assertOk()
            val plan = SetupPlan.of(NodeTemplate.GATEWAY, settings.settings.first(), before, group = null)
            backgroundScope.launch { bench.setup.write(plan.values).toList() }
            advanceTimeBy(20.seconds)
            val gateway = bench.bluetooth()
            val steps = setUp(bench, prepare(bench))
            assertFalse(steps.last().leavesBluetooth)
            assertEquals(BluetoothState.OWN_PIN, nodes.bluetooth.first()[collar])

            bench.collars.visit(GatewayTarget.Simulated("test", collar)).assertOk()
            val access = bench.bluetooth()
            val known = assertNotNull(pins.read(collar).assertOk()).pin
            assertEquals(listOf(BluetoothState.OWN_PIN, BluetoothState.OWN_PIN), listOf(gateway.state, access.state))
            assertEquals(listOf(pins.read(NodeNum(1)).assertOk()?.pin, known), listOf(gateway.pin, access.pin))
            assertTrue(gateway.pin != known, "Each one has another one")
            for (pin in listOf(gateway.pin!!, known)) assertFalse(logs.any { pin.reveal() in it })
        }

    private suspend fun Bench.bluetooth(): BluetoothAccess =
        assertNotNull(gateway.readLocalConfig().assertOk().bluetooth)

    @Test
    fun `the Bluetooth of a collar is turned off if the user wants, and only when it obeys by radio`() =
        runTest {
            settings.set(Defaults.PRV_NODE_BLUETOOTH, NodeBluetooth.DISABLED)
            val bench = bench()
            assertTrue(setUp(bench, prepare(bench)).last().leavesBluetooth)
            advanceTimeBy(1.minutes)
            assertEquals(BluetoothState.OFF, nodes.bluetooth.first()[collar])
            assertEquals(
                CommandType.TURN_OFF_BLUETOOTH,
                commands
                    .latest(collar)
                    .first()
                    .maxBy { it.queuedAt }
                    .type,
            )
        }

    @Test
    fun `a collar that does not obey keeps its Bluetooth, with its own PIN`() =
        runTest {
            settings.set(Defaults.PRV_NODE_BLUETOOTH, NodeBluetooth.DISABLED)
            val bench = bench(orderAnswers = 0.0)
            assertFalse(setUp(bench, prepare(bench)).last().leavesBluetooth)
            assertEquals(BluetoothState.OWN_PIN, nodes.bluetooth.first()[collar])
        }

    /** What it has, without the way that it takes to know it: the Bluetooth of a simulated node is never far. */
    private suspend fun TestScope.wholeOf(bench: Bench): NodeConfiguration {
        val whole =
            bench.collars
                .visit(GatewayTarget.Simulated("test", collar))
                .assertOk()
                .configuration
        bench.collars.leave()
        advanceTimeBy(10.seconds)
        return whole
    }

    /** RF-PRV-06. */
    @Test
    fun `a collar that was reset recovers its whole configuration`() =
        runTest {
            settings.set(Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS, 90)
            val bench = bench(events = """{ "type": "factory_reset", "atSec": 1500 }""")
            val ready = prepare(bench)
            setUp(bench, ready)
            // Afterwards it changes by radio, and the template is not what it was.
            val friend = PublicKey("ZnJpZW5k")
            bench.scheduler.submit(collar, CommandType.ADD_ADMINISTRATOR, key = friend).assertOk()
            bench.scheduler.submit(collar, CommandType.TURN_OFF_BLUETOOTH).assertOk()
            advanceTimeBy(3.minutes)
            settings.set(Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS, 300)
            val before = wholeOf(bench)
            assertTrue(friend in before.administrators.orEmpty())
            assertEquals(90 to BluetoothState.OFF, before.positionBroadcastSec to before.bluetooth?.state)

            advanceTimeBy(26.minutes)
            val reset = bench.meetCollar()
            assertTrue(reset.isNew)
            assertEquals(BluetoothState.FACTORY_PIN, reset.configuration.bluetooth?.state)
            val copy = bench.collars.copiesFor(reset).single()
            assertTrue(copy.isLostIn(reset))
            assertEquals("Luna", copy.name)
            val steps = setUp(bench, ready, copy)
            assertTrue(steps.last().isComplete, steps.last().toString())
            assertTrue(steps.last().leavesBluetooth)

            advanceTimeBy(1.minutes)
            assertEquals(before, wholeOf(bench))
            // And it is ready for the next time.
            assertEquals(listOf(copy), copies.copies.first().map { it.copy(savedAt = copy.savedAt) })
        }
}

private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
