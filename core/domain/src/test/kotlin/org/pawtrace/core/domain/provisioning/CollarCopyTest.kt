package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCollarCopyRepository
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** What is kept of each collar, and when it is of use (RF-PRV-06). */
class CollarCopyTest {
    private val clock = FakeClock(Samples.START)
    private val logger = MaskingLogger(SecretMasker()) {}
    private val profile = DefaultProtocolProfile.value
    private val copies = InMemoryCollarCopyRepository()
    private val luna = Samples.collarCopy(Samples.NODE, "Luna")
    private val alba = luna.configuration.administrators!!.single()
    private val factory =
        NodeConfiguration(
            administrators = emptySet(),
            positionBroadcastSec = 900,
            bluetooth = BluetoothAccess(isOn = true, BluetoothLock.FACTORY_PIN),
        )

    private val setup: CollarSetup =
        run {
            val mesh = FakeMeshGateway()
            val nodes = InMemoryNodeRepository()
            val settings = InMemorySettingsRepository()
            val commands = InMemoryCommandRepository()
            val scheduler =
                CommandScheduler(
                    mesh,
                    commands,
                    InMemoryIntervalRepository(),
                    settings,
                    clock,
                    logger,
                    profile,
                    nodePins(),
                )
            val check = MeshCheck(nodes, InMemoryPositionRepository(nodes), commands, scheduler, settings)
            val node = NodeSetup(mesh, JsonHardwareRegistry(), profile, nodePins())
            CollarSetup(mesh, ConnectionChoice(), node, check, nodes, copies, settings, clock, profile)
        }

    private suspend fun collar(
        configuration: NodeConfiguration = factory,
        node: NodeNum = Samples.NODE,
    ) = NodeSnapshot(
        GatewayInfo(node, "2.7.0", hwModel = "TRACKER_T1000_E"),
        configuration,
        (JsonHardwareRegistry().capabilitiesOf("TRACKER_T1000_E") as AppResult.Ok).value,
        NodePin("482913"),
    )

    private suspend fun home(key: PublicKey): Readiness.Ready {
        val groups = GroupChannels(InMemorySecretStore(), SecretMasker(), profile)
        val contact = NodeContact(NodeNum(1), NodeName("Mine", "Mine"), key)
        return Readiness.Ready(
            GatewayInfo(NodeNum(1), "2.7.0", contact = contact),
            "EU_868",
            assertIs<AppResult.Ok<GroupChannel>>(groups.create("Animals")).value,
        )
    }

    @Test
    fun `it has neither the network nor the secrets`() {
        val key = Secret(ByteArray(32) { 7 })
        val whole =
            luna.configuration.copy(
                region = "EU_868",
                mainChannel = NodeChannel("Animals", key, isPublic = false, positionPrecisionBits = 32),
                positionInOtherChannels = false,
                bluetooth = BluetoothAccess(isOn = false, BluetoothLock.OWN_PIN, NodePin("604218")),
            )
        assertEquals(luna, CollarCopy.of(Samples.NODE, whole, Samples.START))
        assertThrows<IllegalArgumentException> { CollarCopy(Samples.NODE, whole, savedAt = Samples.START) }
        val text = CollarCopies.textOf(CollarCopy.of(Samples.NODE, whole, Samples.START))
        assertFalse("604218" in text || "Animals" in text)
        assertEquals(luna, CollarCopies.read(Samples.NODE, Samples.START, text))
    }

    @Test
    fun `what another version of the app knows does not stop this one`() {
        val text = """{ "role": "FLYING", "positionFlags": ["DOP", "SMELL"] }"""
        val copy = CollarCopies.read(Samples.NODE, Samples.START, text)
        assertEquals(null, copy.configuration.role)
        assertEquals(1, copy.configuration.positionFlags?.size)
        assertTrue(copy.isBluetoothOn)
    }

    @Test
    fun `a collar has lost its configuration if it has no region or obeys nobody that it knew`() =
        runTest {
            assertTrue(luna.isLostIn(collar()))
            val setUp = luna.configuration.copy(region = "EU_868")
            assertFalse(luna.isLostIn(collar(setUp)))
            assertFalse(luna.isLostIn(collar(setUp.copy(administrators = setOf(alba, PublicKey("bmV3"))))))
            assertTrue(luna.isLostIn(collar(setUp.copy(administrators = setOf(PublicKey("bmV3"))))))
            assertFalse(luna.isLostIn(collar(node = NodeNum(5))))
        }

    @Test
    fun `it follows what the collar says by radio, and not what it does for a while`() =
        runTest {
            copies.save(luna)
            clock.advanceBy(5.minutes)
            val keys = setOf(alba, PublicKey("bmV3"))
            val open = BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN)
            val events =
                flowOf(
                    MeshEvent.IntervalsReported(Samples.NODE, TrackerIntervals(15, 5)),
                    MeshEvent.AdministratorsReported(Samples.NODE, keys),
                    MeshEvent.BluetoothReported(Samples.NODE, open),
                    MeshEvent.BluetoothReported(NodeNum(5), open),
                )
            val keeper = CopyKeeper(copies, clock, logger)
            keeper.run(events)
            val expected = luna.obeying(keys, clock.now()).withBluetooth(isOn = true, clock.now())
            assertEquals(listOf(expected), copies.copies.first())
            // The same again says nothing new.
            clock.advanceBy(5.minutes)
            keeper.run(events)
            assertEquals(listOf(expected), copies.copies.first())
        }

    @Test
    fun `a new collar can be as any other, and one that is in use only as itself`() =
        runTest {
            val nala = Samples.collarCopy(NodeNum(5), "Nala", Samples.START + 5.minutes)
            val oldNala = Samples.collarCopy(NodeNum(6), "Nala")
            listOf(luna, nala, oldNala).forEach { copies.save(it) }
            assertEquals(listOf(luna, nala), setup.copiesFor(collar()))
            assertEquals(listOf(nala, luna), setup.copiesFor(collar(node = NodeNum(9))))
            assertEquals(listOf(luna), setup.copiesFor(collar(luna.configuration.copy(region = "EU_868"))))
        }

    @Test
    fun `the copy goes before the template, and the network is that of today`() =
        runTest {
            val home = home(PublicKey("bWluZQ=="))
            val plan = setup.plan(collar(), home, NodeName("Luna 2", "Luna"), AppSettings.DEFAULT, luna)
            val values = plan.values
            assertEquals("EU_868" to home.group.name, values.region to values.mainChannel?.name)
            assertEquals(setOf(alba, PublicKey("bWluZQ==")), values.administrators)
            assertEquals("Luna 2", values.name?.long)
            assertEquals(90, values.positionBroadcastSec)
            assertTrue(Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS.default != 90)
            assertEquals(NodePin("482913"), values.bluetooth?.pin)
            assertEquals(emptySet(), plan.limits)
            assertTrue(plan.changes.any { it.field == NodeField.POSITION_BROADCAST })
        }

    @Test
    fun `the node of the user goes before those that the collar obeyed`() =
        runTest {
            val others = (1..profile.maxAdminKeys).map { PublicKey("b3RoZXI$it") }.toSet()
            val full = luna.obeying(others, Samples.START)
            val mine = PublicKey("bWluZQ==")
            val plan = setup.plan(collar(), home(mine), null, AppSettings.DEFAULT, full)
            assertEquals(setOf(mine), plan.values.administrators)
            assertEquals(setOf(TemplateLimit.OLD_ADMINISTRATORS), plan.limits)
            // Those that the collar obeys now stay, because nobody knows which one is not needed.
            val busy = setup.plan(collar(factory.copy(administrators = others)), home(mine), null, AppSettings.DEFAULT)
            assertEquals(null, busy.values.administrators)
            assertEquals(setOf(TemplateLimit.ADMINISTRATORS), busy.limits)
        }
}
