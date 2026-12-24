package org.pawtrace.core.mesh.firmware

import android.Manifest.permission.ACCESS_LOCAL_NETWORK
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
import okio.ByteString.Companion.encodeUtf8
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ModuleSettings
import org.meshtastic.sdk.getOrThrow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.mesh.MeshtasticGateway
import org.pawtrace.core.mesh.protocol.Capture
import org.pawtrace.core.mesh.protocol.MeshSession
import org.pawtrace.core.mesh.protocol.NodeAdmin
import org.pawtrace.core.mesh.protocol.RecordedNode
import org.pawtrace.core.mesh.protocol.START
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.channelOf
import org.pawtrace.core.mesh.protocol.isOlder
import org.pawtrace.core.mesh.transport.Transports
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The app against the real firmware of Meshtastic, which also runs in a computer without a radio. It
 * finds what the captures can not: that a new version answers in another way. `docs/COMPATIBILITY.md`
 * says how to run it. The time is that of the clock on the wall, because the firmware does not wait.
 */
@RunWith(AndroidJUnit4::class)
class RealFirmwareTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val target =
        System.getProperty("pawtrace.firmwareNode").orEmpty().split(":").let { (host, port) ->
            GatewayTarget.Tcp(host, port.toInt())
        }
    private val profile = DefaultProtocolProfile.value
    private val began = TimeSource.Monotonic.markNow()
    private val clock = Clock { START + began.elapsedNow() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gateway =
        MeshtasticGateway(context, scope, InMemorySettingsRepository(), clock, SilentLogger, Dispatchers.IO)

    @Before
    fun setUp() = shadowOf(context).grantPermissions(ACCESS_LOCAL_NETWORK)

    @After
    fun tearDown() = scope.cancel()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(4.minutes) { block() } }

    /** The app does not write anything in a node that is not ready yet, so this goes below it. */
    private suspend fun prepare(
        region: String,
        channelKey: ByteString = PUBLIC_KEY,
    ) {
        val done = CompletableDeferred<AppResult<Unit>>()
        val transport = checkNotNull(Transports(context, SilentLogger, Dispatchers.IO).transport(target, profile))
        val session = MeshSession(transport, profile, clock, SilentLogger)
        val job =
            scope.launch {
                runCatching {
                    session.run({}) { _, client ->
                        client.admin.setChannel(mainChannel(channelKey)).getOrThrow()
                        done.complete(NodeAdmin(client.admin).write(NodeConfiguration(region)))
                    }
                }.onFailure(done::completeExceptionally)
            }
        done.await().assertOk()
        job.cancel()
        delay(RESTART)
    }

    /** With whole positions: with no precision the node would not send them. */
    private fun mainChannel(key: ByteString): Channel {
        val channel = channelOf(0, "", key, Channel.Role.PRIMARY)
        val precision = ModuleSettings.Builder().apply { position_precision = Int.SIZE_BITS }.build()
        val settings = checkNotNull(channel.settings).newBuilder().apply { module_settings = precision }.build()
        return channel.newBuilder().apply { this.settings = settings }.build()
    }

    private suspend fun connect(): ConnectionState {
        gateway.connect(target, profile)
        return gateway.connectionState.first {
            it is ConnectionState.Ready || it is ConnectionState.Incompatible || it is ConnectionState.Failed
        }
    }

    /** The first one of its kind from now on. */
    private inline fun <reified E : MeshEvent> next(crossinline isWanted: (E) -> Boolean = { true }): Deferred<E> =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            gateway.events.filterIsInstance<E>().first { isWanted(it) }
        }

    private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value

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
    fun `a capture of it has no key, and the app can not tell it from the node`() =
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
            assertEquals(real, repeated.await())
            job.cancel()
        }

    private companion object {
        /** It saves the changes and starts again. */
        val RESTART = 15.seconds
        const val NOBODY = 0x12345678L

        /** Of the versions that were tried: 2.7.15 does not have the limit. */
        const val FIRST_WITH_LIMIT = "2.7.26"
        val FAST = NodeConfiguration(positionBroadcastSec = 60, smartBroadcast = false)

        /** The firmware takes this byte for the key that everyone knows. */
        val PUBLIC_KEY = ByteString.of(1)
        val PRIVATE_KEY = "this is a key of the tests only!".encodeUtf8()
    }
}
