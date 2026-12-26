package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.Config
import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.sdk.AdminResultException
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.SendFailure
import org.meshtastic.sdk.SendState
import org.meshtastic.sdk.getOrThrow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.NodeNum
import java.io.IOException
import kotlin.time.Duration

/** The settings of a [node] that is only reached through the mesh. [CollarAdmin] says what to do with them. */
internal class CollarConfigs(
    private val client: RadioClient,
    private val node: NodeNum,
    private val timeout: Duration,
) {
    /** The packet goes by itself, because the SDK does not ask the mesh to confirm those of a batch. */
    suspend fun write(config: Config): AppResult<Unit> =
        try {
            client.admin
                .forNode(node.id)
                .withRpcTimeout(timeout)
                .setConfig(config)
                .getOrThrow()
            AppResult.Ok(Unit)
        } catch (e: AdminResultException) {
            AppResult.Err(e.appError)
        }

    /**
     * The SDK (0.9.3) asks for a configuration without a confirmation, and to those packets the firmware gives no
     * hops: only the neighbours of the gateway would get them, and nobody would repeat a lost one. So this
     * packet asks for it. What the SDK does with the answers is the same.
     */
    suspend fun <T : Any> ask(
        type: ConfigType,
        content: (Config) -> T?,
    ): AppResult<T> =
        coroutineScope {
            val id = CompletableDeferred<Int>()
            // It listens before it asks, because the answer can be very fast.
            val answer =
                async(start = CoroutineStart.UNDISPATCHED) {
                    client.packets.mapNotNull { packet -> packet.answerTo(id)?.let(content) }.first()
                }
            val message = client.send(question(node, type))
            id.complete(message.id.raw)
            val failure = async { message.state.mapNotNull { it.failure() }.first() }
            val result =
                withTimeoutOrNull(timeout) {
                    select {
                        answer.onAwait { AppResult.Ok(it) }
                        failure.onAwait { AppResult.Err(it) }
                    }
                }
            coroutineContext.cancelChildren()
            result ?: AppResult.Err(AppError.Timeout("node configuration"))
        }

    /** Only if it is encrypted for the gateway: who sends a packet travels in the clear, and anyone can write it. */
    private suspend fun MeshPacket.answerTo(question: CompletableDeferred<Int>): Config? {
        val content = decoded?.takeIf { from == node.id.raw && pki_encrypted && it.portnum == PortNum.ADMIN_APP }
        if (content == null || content.request_id != question.await()) return null
        return try {
            AdminMessage.ADAPTER.decode(content.payload).get_config_response
        } catch (_: IOException) {
            null
        }
    }

    /** The SDK stops waiting before the user does, and the answer can still come. */
    private fun SendState.failure(): AppError? {
        val reason = (this as? SendState.Failed)?.reason
        return reason?.takeUnless { it == SendFailure.AckTimeout || it == SendFailure.Timeout }?.appError
    }
}

private fun question(
    node: NodeNum,
    type: ConfigType,
): MeshPacket {
    val question = AdminMessage.Builder().apply { get_config_request = type }.build()
    val content =
        Data
            .Builder()
            .apply {
                portnum = PortNum.ADMIN_APP
                payload = AdminMessage.ADAPTER.encode(question).toByteString()
                want_response = true
            }.build()
    return MeshPacket
        .Builder()
        .apply {
            to = node.id.raw
            want_ack = true
            decoded = content
        }.build()
}
