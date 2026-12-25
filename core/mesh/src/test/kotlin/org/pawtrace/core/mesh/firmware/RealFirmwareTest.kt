package org.pawtrace.core.mesh.firmware

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.ByteString
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.sdk.getOrThrow
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.changesTo
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.mesh.MeshtasticGateway
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.PRIVATE_KEY
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.PUBLIC_KEY
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.RESTART
import org.pawtrace.core.mesh.firmware.FirmwareNode.Companion.mainChannel
import org.pawtrace.core.mesh.protocol.Capture
import org.pawtrace.core.mesh.protocol.MeshSession
import org.pawtrace.core.mesh.protocol.NodeAdmin
import org.pawtrace.core.mesh.protocol.RecordedNode
import org.pawtrace.core.mesh.protocol.START
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.isOlder
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset.LONG_FAST
import org.pawtrace.core.model.RadioPreset.MEDIUM_SLOW
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/**
 * The app against the real firmware of Meshtastic, which also runs in a computer without a radio. It
 * finds what the captures can not: that a new version answers in another way. `docs/COMPATIBILITY.md`
 * says how to run it. The time is that of the clock on the wall, because the firmware does not wait.
 */
@RunWith(AndroidJUnit4::class)
class RealFirmwareTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val profile = DefaultProtocolProfile.value
    private val began = TimeSource.Monotonic.markNow()
    private val clock = Clock { START + began.elapsedNow() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val node = FirmwareNode("pawtrace.firmwareNode", scope, clock)
    private val gateway =
        MeshtasticGateway(context, scope, InMemorySettingsRepository(), clock, SilentLogger, Dispatchers.IO, nodePins())

    @After
    fun tearDown() = scope.cancel()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(4.minutes) { block() } }

    private suspend fun prepare(
        region: String,
        channelKey: ByteString = PUBLIC_KEY,
    ) = node.change { _, client ->
        client.admin.setChannel(mainChannel(channelKey)).getOrThrow()
        NodeAdmin(client.admin, DefaultProtocolProfile.value).write(NodeConfiguration(region)).assertOk()
    }

    private suspend fun connect(): ConnectionState {
        gateway.connect(node.target, profile)
        return gateway.connectionState.first {
            it is ConnectionState.Ready || it is ConnectionState.Incompatible || it is ConnectionState.Failed
        }
    }

    /** The first one of its kind from now on. */
    private inline fun <reified E : MeshEvent> next(crossinline isWanted: (E) -> Boolean = { true }): Deferred<E> =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            gateway.events.filterIsInstance<E>().first { isWanted(it) }
        }

    @Test
    fun `a node without a region says so, and works once it has one`() =
        test {
            prepare("UNSET")
            val unset = assertIs<ConnectionState.Incompatible>(connect())
            assertEquals(setOf(GatewayProblem.REGION_NOT_SET), unset.problems)
            gateway.disconnect()
            prepare("EU_868")
            val ready = assertIs<ConnectionState.Ready>(connect())
            println("Firmware ${ready.gateway.firmware}")
            assertEquals("EU_868", gateway.readLocalConfig().assertOk().region)
        }

    @Test
    fun `its configuration changes, and stays after it restarts`() =
        test {
            prepare("EU_868", channelKey = PRIVATE_KEY)
            assertEquals(FAST, paceAfterRestart())
            assertEquals("EU_868", gateway.readLocalConfig().assertOk().region, "What was not asked to change")
        }

    /** What the assistant writes in a node that comes from the shop (UJ-02). */
    @Test
    fun `a new node gets its region, its key, a name, a network and an administrator`() =
        test {
            prepare("UNSET")
            gateway.connect(node.target, profile, isForSetup = true).assertOk()
            for (slot in listOf(FrequencySlot.PUBLIC_MESH, FrequencySlot.BY_CHANNEL_NAME)) {
                val wanted =
                    NodeConfiguration(
                        region = "US",
                        radioPreset = if (slot == FrequencySlot.PUBLIC_MESH) LONG_FAST else MEDIUM_SLOW,
                        frequencySlot = slot,
                        mainChannel = NodeChannel("Animals", Secret(PRIVATE_KEY.toByteArray()), isPublic = false, 32),
                        positionInOtherChannels = false,
                        name = NodeName("Ñandú of the test", "Ña"),
                        administrators = setOf(PublicKey(PRIVATE_KEY.base64())),
                        bluetooth = BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, NodePin("482913")),
                    )
                gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(wanted)).assertOk()
                delay(RESTART)
                val info = gateway.connect(node.target, profile, isForSetup = true).assertOk()
                assertEquals(wanted.name, info.contact?.name)
                assertEquals(emptyList(), gateway.readLocalConfig().assertOk().changesTo(wanted))
            }
        }

    /** That is why the collars need a private channel (SDD §9.8). */
    @Test
    fun `in the public channel a recent node does not keep a fast pace`() =
        test {
            prepare("EU_868")
            val after = paceAfterRestart()
            val firmware = assertIs<ConnectionState.Ready>(gateway.connectionState.value).gateway.firmware
            val expected = if (isOlder(firmware, FIRST_WITH_LIMIT)) FAST else FAST.copy(positionBroadcastSec = 3600)
            assertEquals(expected, after, firmware)
        }

    /** What is left of a fixed and fast pace, which is what a collar needs. */
    private suspend fun paceAfterRestart(): NodeConfiguration {
        assertIs<ConnectionState.Ready>(connect())
        gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(FAST)).assertOk()
        delay(RESTART)
        assertIs<ConnectionState.Ready>(connect())
        val after = gateway.readLocalConfig().assertOk()
        return NodeConfiguration(
            positionBroadcastSec = after.positionBroadcastSec,
            smartBroadcast = after.smartBroadcast,
        )
    }

    @Test
    fun `it says how it is, and that nobody answers a message`() =
        test {
            prepare("EU_868")
            val report = next<MeshEvent.TelemetryReceived>()
            val ready = assertIs<ConnectionState.Ready>(connect())
            assertEquals(ready.gateway.nodeNum, report.await().telemetry.nodeNum)
            val end = next<MeshEvent.CommandResult> { it.status == CommandStatus.EXPIRED }
            val command = gateway.sendText(NodeNum(NOBODY), "Hello?").assertOk()
            assertEquals(command, end.await().command)
        }

    @Test
    fun `a capture of it has no key, and for the rest the app can not tell it from the node`() =
        test {
            prepare("EU_868", channelKey = PRIVATE_KEY)
            gateway.capture.start()
            val real = assertIs<ConnectionState.Ready>(connect()).gateway
            gateway.capture.stop()
            val capture = Capture.parse(gateway.capture.read())
            assertEquals(
                emptyList(),
                capture.messages.filter { it.content.encodeByteString().indexOf(PRIVATE_KEY) >= 0 },
            )

            val repeated = CompletableDeferred<GatewayInfo>()
            val session = MeshSession(RecordedNode(capture.parts).transport(profile), profile, clock, SilentLogger)
            val job = scope.launch { session.run({}) { handshake, _ -> repeated.complete(handshake.gateway) } }
            assertEquals(real.withoutKeys(), repeated.await().withoutKeys())
            job.cancel()
        }

    /** They come from the keys, the names and the Bluetooth settings, which a capture hides. */
    private fun GatewayInfo.withoutKeys() = copy(channelHashes = emptySet(), contact = null, bluetooth = null)

    private companion object {
        const val NOBODY = 0x12345678L

        /** Of the versions that were tried: 2.7.15 does not have the limit. */
        const val FIRST_WITH_LIMIT = "2.7.26"
        val FAST = NodeConfiguration(positionBroadcastSec = 60, smartBroadcast = false)
    }
}
