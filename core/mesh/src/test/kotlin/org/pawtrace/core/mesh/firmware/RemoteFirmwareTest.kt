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
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.mesh.MeshtasticGateway
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.PRIVATE_KEY
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.RESTART
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.mainChannel
import org.pawtrace.core.mesh.protocol.NodeAdmin
import org.pawtrace.core.mesh.protocol.START
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.id
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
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
        MeshtasticGateway(context, scope, InMemorySettingsRepository(), clock, SilentLogger, Dispatchers.IO)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `a collar changes its pace, and goes back to its own`() =
        test {
            val number = meet(isAdministrator = true)
            val own = order(number) { gateway.readIntervals(it) }.intervals()
            val fast = TrackerIntervals(positionSec = own.positionSec / 2, gpsSec = own.gpsSec / 2)
            for (pace in listOf(fast, own)) {
                assertEquals(pace, order(number) { gateway.changeIntervals(it, pace) }.intervals())
                delay(RESTART)
                assertEquals(pace, order(number) { gateway.readIntervals(it) }.intervals(), "After it restarts")
            }
        }

    @Test
    fun `a collar does not obey a gateway that is not its administrator`() =
        test {
            val number = meet(isAdministrator = false)
            val end = assertIs<MeshEvent.CommandResult>(order(number) { gateway.readIntervals(it) }.last())
            assertEquals(CommandStatus.FAILED to AppError.NotAuthorized, end.status to end.error)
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

    private suspend fun prepare(client: RadioClient) {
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
        NodeAdmin(client.admin).write(NodeConfiguration("EU_868")).assertOk()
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
                        if (it is MeshEvent.IntervalsReported || it is MeshEvent.CommandResult) emit(it)
                        it !is MeshEvent.CommandResult || it.status !in ENDS
                    }.toList()
            }
        send(node).assertOk()
        return events.await()
    }

    private fun List<MeshEvent>.intervals(): TrackerIntervals {
        val end = assertIs<MeshEvent.CommandResult>(last())
        assertEquals(CommandStatus.ANSWERED, end.status, "${end.error}")
        return filterIsInstance<MeshEvent.IntervalsReported>().single().intervals
    }

    private companion object {
        val ENDS = setOf(CommandStatus.ANSWERED, CommandStatus.EXPIRED, CommandStatus.FAILED)
    }
}
