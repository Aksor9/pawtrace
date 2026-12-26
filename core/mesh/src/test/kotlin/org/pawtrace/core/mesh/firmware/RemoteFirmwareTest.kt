package org.pawtrace.core.mesh.firmware

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.NetworkConfig.ProtocolFlags
import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.SharedContact
import org.meshtastic.proto.User
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.SendOutcome
import org.meshtastic.sdk.getOrThrow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshEvent.AdministratorsReported
import org.pawtrace.core.domain.mesh.MeshEvent.BluetoothReported
import org.pawtrace.core.domain.mesh.MeshEvent.CommandResult
import org.pawtrace.core.domain.mesh.MeshEvent.IntervalsReported
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.mesh.MeshtasticGateway
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.PRIVATE_KEY
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.RESTART
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.mainChannel
import org.pawtrace.core.mesh.protocol.NodeAdmin
import org.pawtrace.core.mesh.protocol.START
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.id
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.io.encoding.Base64
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/**
 * The orders to a collar through the mesh, between two nodes that run the real firmware (SDD §9.8). They have
 * no radio, but the firmware can also send its packets to the nodes of the same network.
 * `docs/COMPATIBILITY.md` says how to run it.
 */
@RunWith(AndroidJUnit4::class)
class RemoteFirmwareTest {
    private val began = TimeSource.Monotonic.markNow()
    private val clock = Clock { START + began.elapsedNow() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val near = FirmwareNode("pawtrace.firmwareNode", scope, clock)
    private val collar = FirmwareNode("pawtrace.firmwareCollar", scope, clock)
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val gateway =
        MeshtasticGateway(context, scope, InMemorySettingsRepository(), clock, SilentLogger, Dispatchers.IO, nodePins())

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `a collar changes its pace, and goes back to its own`() =
        test {
            val number = meet(isAdministrator = true)
            val own = order(number) { gateway.administer(it, CollarOrder.ReadIntervals) }.intervals()
            val fast = TrackerIntervals(positionSec = own.positionSec / 2, gpsSec = own.gpsSec / 2)
            for (pace in listOf(fast, own)) {
                assertEquals(
                    pace,
                    order(number) { gateway.administer(it, CollarOrder.ChangeIntervals(pace)) }.intervals(),
                )
                delay(RESTART)
                assertEquals(
                    pace,
                    order(number) { gateway.administer(it, CollarOrder.ReadIntervals) }.intervals(),
                    "After it restarts",
                )
            }
        }

    @Test
    fun `a collar does not obey a gateway that is not its administrator`() =
        test {
            val number = meet(isAdministrator = false)
            val end =
                assertIs<CommandResult>(
                    order(number) { gateway.administer(it, CollarOrder.ReadIntervals) }.last(),
                )
            assertEquals(CommandStatus.FAILED to AppError.NotAuthorized, end.status to end.error)
        }

    /** RF-EXP-05. With all of them, its answer is the longest one that the app asks for. */
    @Test
    fun `a collar takes as many administrators as it can, and keeps its own key`() =
        test {
            val number = meet(isAdministrator = true)
            val first = order(number) { gateway.administer(it, CollarOrder.ReadAdministrators) }.administrators()
            assertEquals(1, first.size)
            val limit = DefaultProtocolProfile.value.maxAdminKeys
            val all = first + (1 until limit).map { PublicKey(Base64.encode(ByteArray(KEY_SIZE) { _ -> it.toByte() })) }
            for (wanted in listOf(all, first)) {
                val change = CollarOrder.ChangeAdministrators { AppResult.Ok(wanted) }
                assertEquals(wanted, order(number) { gateway.administer(it, change) }.administrators())
                delay(RESTART)
                // With another key, the collar would not understand the gateway.
                val after = order(number) { gateway.administer(it, CollarOrder.ReadAdministrators) }.administrators()
                assertEquals(wanted, after, "After it restarts")
            }
        }

    /** RF-PRV-08. The node of the tests has no Bluetooth, but it keeps what it should do with it. */
    @Test
    fun `the Bluetooth of a collar goes off and comes back by radio, with a PIN of its own`() =
        test {
            val number = meet(isAdministrator = true)
            val pin = NodePin("482913")
            val states =
                listOf<(BluetoothAccess) -> BluetoothAccess>(
                    { it.copy(isOn = false) },
                    { BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, pin) },
                ).map { change ->
                    val told = order(number) { gateway.administer(it, CollarOrder.ChangeBluetooth(change)) }.bluetooth()
                    delay(RESTART)
                    val after = order(number) { gateway.administer(it, CollarOrder.ReadBluetooth) }.bluetooth()
                    assertEquals(told, after, "After it restarts")
                    after
                }
            assertEquals(listOf(BluetoothState.OFF, BluetoothState.OWN_PIN), states.map { it.state })
            assertEquals(pin, states.last().pin)
        }

    /** The way of the assistant (UJ-02): only the app touches the nodes, one after the other. */
    @Test
    fun `a collar that the app sets up is heard and obeys at once`() =
        test {
            listOf(near, collar).map { scope.async { it.change { _, client -> prepare(client, "UNSET") } } }.awaitAll()
            val network =
                NodeConfiguration(
                    region = "EU_868",
                    radioPreset = RadioPreset.LONG_FAST,
                    frequencySlot = FrequencySlot.PUBLIC_MESH,
                    mainChannel = NodeChannel("Animals", Secret(PRIVATE_KEY.toByteArray()), isPublic = false, 32),
                )
            val home = checkNotNull(setUp(near, network).contact)
            val pace = NodeConfiguration(positionBroadcastSec = 60, gpsUpdateSec = 30, smartBroadcast = false)
            val own = network.updatedWith(pace).copy(administrators = setOf(home.publicKey))
            val other = checkNotNull(setUp(collar, own).contact)
            gateway.introduce(home).assertOk()

            gateway.connect(near.target, DefaultProtocolProfile.value).assertOk()
            gateway.introduce(other).assertOk()
            val intervals = order(other.node) { gateway.administer(it, CollarOrder.ReadIntervals) }.intervals()
            assertEquals(TrackerIntervals(positionSec = 60, gpsSec = 30), intervals)
        }

    private suspend fun setUp(
        node: FirmwareNode,
        values: NodeConfiguration,
    ): GatewayInfo {
        gateway.connect(node.target, DefaultProtocolProfile.value, isForSetup = true).assertOk()
        gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(values)).assertOk()
        delay(RESTART)
        return gateway.connect(node.target, DefaultProtocolProfile.value, isForSetup = true).assertOk()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(4.minutes) { block() } }

    /** Both in the same private channel, and each one with the key of the other. Returns the number of the collar. */
    private suspend fun meet(isAdministrator: Boolean): NodeNum {
        listOf(near, collar).map { scope.async { it.change { _, client -> prepare(client) } } }.awaitAll()
        val (first, second) = listOf(near, collar).map { scope.async { it.use(::contact) } }.awaitAll()
        collar.change { own, client ->
            introduce(client, own, first)
            val security =
                checkNotNull(
                    client.admin
                        .getConfig(ConfigType.SECURITY_CONFIG)
                        .getOrThrow()
                        .security,
                )
            val keys = listOfNotNull(first.user?.public_key?.takeIf { isAdministrator })
            val change = security.newBuilder().apply { admin_key = keys }.build()
            client.admin.setConfig(Config.Builder().apply { this.security = change }.build()).getOrThrow()
        }
        near.use { own, client -> introduce(client, own, second) }
        gateway.connect(near.target, DefaultProtocolProfile.value)
        gateway.connectionState.first { it is ConnectionState.Ready }
        return NodeNum(second.node_num.toUInt().toLong())
    }

    private suspend fun prepare(
        client: RadioClient,
        region: String = "EU_868",
    ) {
        client.admin.setChannel(mainChannel(PRIVATE_KEY)).getOrThrow()
        val before =
            checkNotNull(
                client.admin
                    .getConfig(ConfigType.NETWORK_CONFIG)
                    .getOrThrow()
                    .network,
            )
        val shared = before.newBuilder().apply { enabled_protocols = ProtocolFlags.UDP_BROADCAST.value }.build()
        client.admin.setConfig(Config.Builder().apply { network = shared }.build()).getOrThrow()
        NodeAdmin(client.admin, DefaultProtocolProfile.value).write(NodeConfiguration(region)).assertOk()
    }

    /** What a node says of itself, with its key. */
    private suspend fun contact(
        own: NodeNum,
        client: RadioClient,
    ): SharedContact {
        val security =
            checkNotNull(
                client.admin
                    .getConfig(ConfigType.SECURITY_CONFIG)
                    .getOrThrow()
                    .security,
            )
        val user = client.nodeSnapshot()[own.id]?.user ?: User.Builder().build()
        return SharedContact
            .Builder()
            .apply {
                node_num = own.id.raw
                this.user = user.newBuilder().apply { public_key = security.public_key }.build()
            }.build()
    }

    /** The nodes also say it through the mesh, but at most every ten minutes. */
    private suspend fun introduce(
        client: RadioClient,
        own: NodeNum,
        contact: SharedContact,
    ) {
        val order = AdminMessage.Builder().apply { add_contact = contact }.build()
        val content =
            Data
                .Builder()
                .apply {
                    portnum = PortNum.ADMIN_APP
                    payload = AdminMessage.ADAPTER.encode(order).toByteString()
                }.build()
        val packet =
            MeshPacket
                .Builder()
                .apply {
                    to = own.id.raw
                    want_ack = true
                    decoded = content
                }.build()
        assertEquals(SendOutcome.Success, client.send(packet).await())
    }

    /** What the app hears until the order ends. */
    private suspend fun order(
        node: NodeNum,
        send: suspend (NodeNum) -> AppResult<CommandHandle>,
    ): List<MeshEvent> {
        val events =
            scope.async(start = CoroutineStart.UNDISPATCHED) {
                gateway.events
                    .transformWhile {
                        if (it is CommandResult || it::class in ANSWERS) emit(it)
                        it !is CommandResult || it.status !in ENDS
                    }.toList()
            }
        send(node).assertOk()
        return events.await()
    }

    private fun List<MeshEvent>.intervals(): TrackerIntervals = answer<IntervalsReported>().intervals

    private fun List<MeshEvent>.administrators(): Set<PublicKey> = answer<AdministratorsReported>().keys

    private fun List<MeshEvent>.bluetooth(): BluetoothAccess = answer<BluetoothReported>().access

    private inline fun <reified T : MeshEvent> List<MeshEvent>.answer(): T {
        val end = assertIs<CommandResult>(last())
        assertEquals(CommandStatus.ANSWERED, end.status, "${end.error}")
        return filterIsInstance<T>().single()
    }

    private companion object {
        const val KEY_SIZE = 32
        val ANSWERS = setOf(IntervalsReported::class, AdministratorsReported::class, BluetoothReported::class)
        val ENDS = setOf(CommandStatus.ANSWERED, CommandStatus.EXPIRED, CommandStatus.FAILED)
    }
}
