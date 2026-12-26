package org.pawtrace.core.mesh.firmware

import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ModuleSettings
import org.meshtastic.sdk.RadioClient
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.mesh.protocol.MeshSession
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.channelOf
import org.pawtrace.core.mesh.transport.Transports
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.nodePins
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

/** A node with the real firmware. Tests set it up below the app, which does not touch it until it is ready. */
internal class FirmwareNode(
    property: String,
    private val scope: CoroutineScope,
    private val clock: Clock,
) {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    val target =
        System
            .getProperty(property)
            .orEmpty()
            .split(":")
            .let { (host, port) -> GatewayTarget.Tcp(host, port.toInt()) }

    init {
        shadowOf(context).grantPermissions(ACCESS_LOCAL_NETWORK)
    }

    suspend fun <T> use(block: suspend (NodeNum, RadioClient) -> T): T {
        val done = CompletableDeferred<T>()
        val profile = DefaultProtocolProfile.value
        val transport =
            checkNotNull(Transports(context, SilentLogger, Dispatchers.IO, nodePins()).transport(target, profile))
        val session = MeshSession(transport, profile, clock, SilentLogger)
        val job =
            scope.launch {
                runCatching {
                    session.run({}) { handshake, client -> done.complete(block(handshake.gateway.nodeNum, client)) }
                }.onFailure(done::completeExceptionally)
            }
        return done.await().also { job.cancel() }
    }

    /** What changes, a node saves it and starts again. */
    suspend fun change(block: suspend (NodeNum, RadioClient) -> Unit) {
        use(block)
        delay(RESTART)
    }

    companion object {
        val RESTART = 15.seconds

        /** The firmware takes this byte for the key that everyone knows. */
        val PUBLIC_KEY = ByteString.of(1)
        val PRIVATE_KEY = "this is a key of the tests only!".encodeUtf8()

        /** With whole positions: with no precision the node would not send them. */
        fun mainChannel(key: ByteString): Channel {
            val channel = channelOf(0, "", key, Channel.Role.PRIMARY)
            val precision = ModuleSettings.Builder().apply { position_precision = Int.SIZE_BITS }.build()
            val settings = checkNotNull(channel.settings).newBuilder().apply { module_settings = precision }.build()
            return channel.newBuilder().apply { this.settings = settings }.build()
        }
    }
}

internal fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
