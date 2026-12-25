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
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.AdminMessage.ConfigType
import org.meshtastic.proto.Config
import org.meshtastic.proto.Config.PositionConfig
import org.meshtastic.proto.Config.SecurityConfig
import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.sdk.AdminResultException
import org.meshtastic.sdk.MeshtasticException
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.SendFailure
import org.meshtastic.sdk.SendState
import org.meshtastic.sdk.getOrThrow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import java.io.IOException
import kotlin.time.Duration

/**
 * What a collar does for its administrators, asked through the mesh (SDD §9.8). The collar must have the key of
 * the gateway among theirs, and the engine of the SDK encrypts and signs for it.
 *
 * @param timeout how long to wait for each answer.
 */
internal class CollarAdmin(
    private val client: RadioClient,
    private val node: NodeNum,
    private val timeout: Duration,
) {
    /** What it says, if it does it. */
    suspend fun carryOut(order: CollarOrder): AppResult<MeshEvent> =
        try {
            when (order) {
                is CollarOrder.ReadIntervals -> readPosition().map { it.report() }
                is CollarOrder.ChangeIntervals -> change(order).map { it.report() }
                is CollarOrder.ReadAdministrators -> readSecurity().map { it.report() }
                is CollarOrder.ChangeAdministrators -> change(order).map { it.report() }
            }
        } catch (_: MeshtasticException.NotConnected) {
            AppResult.Err(AppError.NotConnected)
        }

    private suspend fun readPosition() = ask(ConfigType.POSITION_CONFIG) { it.position }

    /**
     * Only the intervals change, and only if the order can replace the ones that the collar has now. The collar
     * restarts to use them, so if it already has them nothing is written.
     */
    private suspend fun change(order: CollarOrder.ChangeIntervals): AppResult<PositionConfig> =
        readPosition().flatMap { before ->
            val wanted = before.newBuilder()
            wanted.position_broadcast_secs = order.intervals.positionSec
            wanted.gps_update_interval = order.intervals.gpsSec
            val after = wanted.build()
            if (after == before || !order.canReplace(before.intervals)) {
                AppResult.Ok(before)
            } else {
                write(Config.Builder().apply { position = after }.build()).map { after }
            }
        }

    /** Up to the firmware 2.7 it has the private key of the collar, so nobody else can see it. */
    private suspend fun readSecurity() = ask(ConfigType.SECURITY_CONFIG) { it.security }

    /**
     * The rest goes back as it came, with the private key of the collar if it says it: without it, the firmware
     * up to 2.7 makes another one. The one of 2.8 never says it, and keeps the one that it has (SDD §9.9).
     */
    private suspend fun change(order: CollarOrder.ChangeAdministrators): AppResult<SecurityConfig> =
        readSecurity().flatMap { before ->
            order.change(before.administrators).flatMap { keys ->
                if (keys == before.administrators) {
                    AppResult.Ok(before)
                } else {
                    val wanted = before.newBuilder()
                    wanted.admin_key = keys.mapNotNull { it.base64.decodeBase64() }
                    val after = wanted.build()
                    write(Config.Builder().apply { security = after }.build()).map { after }
                }
            }
        }

    /** The packet goes by itself, because the SDK does not ask the mesh to confirm those of a batch. */
    private suspend fun write(config: Config): AppResult<Unit> =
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
    private suspend fun <T : Any> ask(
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

    private fun PositionConfig.report() =
        MeshEvent.IntervalsReported(node, intervals, hasSmartBroadcast = position_broadcast_smart_enabled)

    private fun SecurityConfig.report() = MeshEvent.AdministratorsReported(node, administrators)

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
