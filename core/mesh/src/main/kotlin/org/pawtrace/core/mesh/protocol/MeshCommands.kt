package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import org.meshtastic.proto.Routing
import org.meshtastic.sdk.AdminResult
import org.meshtastic.sdk.MeshtasticException
import org.meshtastic.sdk.NodeId
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.SendFailure
import org.meshtastic.sdk.SendState
import org.meshtastic.sdk.sendDirectMessageOnHeardChannel
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.NodeNum
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration

/** Sends commands to other nodes, and tells with [onEvent] what happens to each one (SDD §9.5). */
internal class MeshCommands(
    private val scope: CoroutineScope,
    private val onEvent: suspend (MeshEvent) -> Unit,
) {
    private val last = AtomicLong()

    /** The position arrives like any other one, and the command only says that it was an answer. */
    fun requestPosition(
        client: RadioClient,
        node: NodeNum,
        timeout: Duration,
    ): AppResult<CommandHandle> {
        val command = nextCommand(node)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            tell(command, CommandStatus.SENT)
            val answer = client.routing.withRpcTimeout(timeout).requestPosition(node.id)
            tell(command, answer.status, answer.error)
        }
        return AppResult.Ok(command)
    }

    suspend fun sendText(
        client: RadioClient,
        node: NodeNum,
        text: String,
    ): AppResult<CommandHandle> =
        try {
            val message = client.sendDirectMessageOnHeardChannel(node.id, text)
            val command = nextCommand(node)
            scope.launch { message.state.untilItEnds().collect { tell(command, it.status, it.error) } }
            AppResult.Ok(command)
        } catch (_: MeshtasticException.PayloadTooLarge) {
            AppResult.Err(AppError.InvalidInput("text"))
        } catch (_: MeshtasticException.NotConnected) {
            AppResult.Err(AppError.NotConnected)
        }

    /** Asks a collar what only its administrators can ask. What it says goes before the end of the command. */
    fun administer(
        client: RadioClient,
        node: NodeNum,
        timeout: Duration,
        profile: ProtocolProfile,
        order: CollarOrder,
    ): AppResult<CommandHandle> {
        val command = nextCommand(node)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            tell(command, CommandStatus.SENT)
            when (val answer = CollarAdmin(client, node, timeout, profile).carryOut(order)) {
                is AppResult.Ok -> {
                    onEvent(answer.value)
                    tell(command, CommandStatus.ANSWERED)
                }

                is AppResult.Err -> {
                    val isSilent = answer.error is AppError.Timeout
                    if (isSilent) {
                        tell(
                            command,
                            CommandStatus.EXPIRED,
                        )
                    } else {
                        tell(command, CommandStatus.FAILED, answer.error)
                    }
                }
            }
        }
        return AppResult.Ok(command)
    }

    private fun nextCommand(node: NodeNum) = CommandHandle(CommandId(last.incrementAndGet()), node)

    private suspend fun tell(
        command: CommandHandle,
        status: CommandStatus,
        error: AppError? = null,
    ) = onEvent(MeshEvent.CommandResult(command, status, error))

    private fun Flow<SendState>.untilItEnds() =
        transformWhile {
            emit(it)
            it == SendState.Queued || it == SendState.Sent
        }

    private val SendState.status: CommandStatus
        get() =
            when (this) {
                SendState.Queued -> CommandStatus.QUEUED
                SendState.Sent -> CommandStatus.SENT
                SendState.Acked, SendState.Delivered -> CommandStatus.ACKNOWLEDGED
                is SendState.Failed -> if (reason in NO_ANSWER) CommandStatus.EXPIRED else CommandStatus.FAILED
            }

    private val AdminResult<*>.status: CommandStatus
        get() =
            when (this) {
                is AdminResult.Success -> CommandStatus.ANSWERED
                AdminResult.Timeout -> CommandStatus.EXPIRED
                is AdminResult.Failed if routingError == Routing.Error.MAX_RETRANSMIT -> CommandStatus.EXPIRED
                else -> CommandStatus.FAILED
            }

    private val SendState.error: AppError?
        get() =
            (this as? SendState.Failed)?.reason?.takeUnless { it in NO_ANSWER }?.appError

    private val AdminResult<*>.error: AppError?
        get() =
            when (this) {
                AdminResult.NodeUnreachable -> AppError.NotConnected
                is AdminResult.Failed -> routingError.error
                else -> null
            }

    private val Routing.Error.error: AppError?
        get() =
            when (this) {
                Routing.Error.MAX_RETRANSMIT -> null
                Routing.Error.NO_RESPONSE -> AppError.NoPosition
                else -> AppError.Refused(name)
            }

    private companion object {
        /** The last one comes from the gateway, which has repeated the packet and heard nothing. */
        val NO_ANSWER = setOf(SendFailure.Timeout, SendFailure.AckTimeout, SendFailure.MaxRetransmit)
    }
}

/** Node numbers of the protocol are unsigned, but the SDK keeps them in an `Int`. */
internal val NodeNum.id: NodeId
    get() = NodeId(value.toInt())
