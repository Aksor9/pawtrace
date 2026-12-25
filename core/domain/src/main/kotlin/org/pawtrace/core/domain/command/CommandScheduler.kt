package org.pawtrace.core.domain.command

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The bell character, which makes a node ring if its external notification is configured (SDD §9.5). */
private const val BELL = "\u0007"

/**
 * The only one that sends commands to the mesh (SDD §9.5). It respects the budget of transmissions and
 * the queue of the gateway, and follows each command until it ends.
 *
 * There must be only one for each gateway.
 */
public class CommandScheduler(
    private val gateway: MeshGateway,
    private val commands: CommandRepository,
    private val intervals: IntervalRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val logger: Logger,
    private val profile: ProtocolProfile,
    private val pins: NodePins,
) {
    /** Held while a command changes, because its answer can arrive before the gateway has given its handle. */
    private val changing = Mutex()
    private val sent = mutableMapOf<CommandHandle, CommandRecordId>()
    private val busyUntil = MutableStateFlow<Instant?>(null)
    private val waiting = MutableStateFlow(emptyMap<CommandRecordId, CommandWait>())

    /** Why each command of the queue has not been sent yet. */
    public val waits: StateFlow<Map<CommandRecordId, CommandWait>> = waiting.asStateFlow()

    /**
     * Puts a command in the queue. If there is already one of the same type for [node] that has not
     * finished, it is that one: asking twice does not send twice.
     *
     * @param key that of the administrator to add or to remove.
     */
    @OptIn(ExperimentalUuidApi::class)
    public suspend fun submit(
        node: NodeNum,
        type: CommandType,
        priority: CommandPriority = CommandPriority.USER,
        key: PublicKey? = null,
    ): AppResult<CommandRecordId> =
        changing.withLock {
            val same =
                commands.unfinished.first().firstOrNull { it.node == node && it.type == type && it.key == key }
            val id = CommandRecordId(Uuid.random().toString())
            val command =
                same?.copy(priority = minOf(same.priority, priority))
                    ?: CommandRecord(id, node, type, priority, clock.now(), key = key)
            if (command == same) AppResult.Ok(same.id) else commands.save(command).map { command.id }
        }

    /** Sends the commands while it is not cancelled. Those that were left from before also count. */
    public suspend fun run(): Unit =
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { gateway.events.collect(::follow) }
            val isConnected = gateway.connectionState.map { it is ConnectionState.Ready }.distinctUntilChanged()
            combine(commands.unfinished, isConnected, busyUntil, settings.settings, ::Situation)
                .collectLatest { it.work() }
        }

    private suspend fun Situation.work() {
        while (true) {
            val plan = unfinished.plan(conditions(), clock.now())
            waiting.value = plan.waits
            // Once something is sent, it has to be written.
            val isDone = withContext(NonCancellable) { plan.carryOut() }
            val lookAgainAt = plan.lookAgainAt.takeUnless { isDone } ?: return
            delay((lookAgainAt - clock.now()).coerceAtLeast(Duration.ZERO))
        }
    }

    private suspend fun Situation.conditions(): SendingConditions {
        val maxPerMinute = settings[Defaults.CMD_MAX_PER_MINUTE]
        return SendingConditions(
            isConnected = isConnected,
            busyUntil = busyUntil,
            sentAt =
                commands
                    .lastSent(maxPerMinute)
                    .logFailure()
                    .getOrNull()
                    .orEmpty()
                    .flatMap { command -> List(command.type.transmissions) { command.sentAt }.filterNotNull() },
            maxPerMinute = maxPerMinute,
            timeout = settings[Defaults.CMD_TIMEOUT_SEC].seconds,
        )
    }

    /** `true` if something changed, and then there is another [Situation]. */
    private suspend fun CommandPlan.carryOut(): Boolean {
        val expired = expired.map { change(it.id) { moveTo(CommandStatus.EXPIRED, clock.now()) } }
        val sent = next?.let { send(it) } ?: false
        return sent || expired.any { it }
    }

    /** It is written before it is sent: if the app dies in between, it does not send it twice. */
    private suspend fun send(command: CommandRecord): Boolean =
        changing.withLock {
            val leaving = command.moveTo(CommandStatus.SENT, clock.now())
            if (commands.save(leaving).logFailure() is AppResult.Err) return false
            when (val result = gateway.send(command)) {
                is AppResult.Ok -> {
                    sent[result.value] = command.id
                }

                is AppResult.Err -> {
                    val failed = leaving.moveTo(CommandStatus.FAILED, clock.now(), result.error.code)
                    commands.save(failed).logFailure()
                }
            }
            true
        }

    private suspend fun MeshGateway.send(command: CommandRecord): AppResult<CommandHandle> =
        when (command.type) {
            CommandType.REQUEST_POSITION -> {
                requestPosition(command.node)
            }

            CommandType.RING -> {
                sendText(command.node, BELL)
            }

            CommandType.READ_INTERVALS -> {
                administer(command.node, CollarOrder.ReadIntervals)
            }

            CommandType.CHANGE_INTERVALS -> {
                changeIntervals(command.node)
            }

            CommandType.READ_ADMINISTRATORS -> {
                administer(command.node, CollarOrder.ReadAdministrators)
            }

            CommandType.ADD_ADMINISTRATOR, CommandType.REMOVE_ADMINISTRATOR -> {
                val change = CollarOrder.ChangeAdministrators { command.administrators(it, profile.maxAdminKeys) }
                administer(command.node, change)
            }

            CommandType.READ_BLUETOOTH -> {
                administer(command.node, CollarOrder.ReadBluetooth)
            }

            CommandType.TURN_ON_BLUETOOTH, CommandType.TURN_OFF_BLUETOOTH -> {
                pins.proposalFor(command.node).flatMap { own ->
                    administer(command.node, CollarOrder.ChangeBluetooth { command.bluetooth(it, own) })
                }
            }
        }

    /** To the ones that it needs when the command leaves, which can be others than when it was asked for. */
    private suspend fun MeshGateway.changeIntervals(node: NodeNum): AppResult<CommandHandle> =
        when (val state = intervals.find(node)) {
            is AppResult.Ok -> {
                state.value?.let { administer(node, CollarOrder.ChangeIntervals(it.requested, it::canReplace)) }
                    ?: AppResult.Err(AppError.NotFound("intervals"))
            }

            is AppResult.Err -> {
                state
            }
        }

    private suspend fun follow(event: MeshEvent) {
        when (event) {
            is MeshEvent.CommandResult -> {
                val id = changing.withLock { sent[event.command] } ?: return
                change(id) { moveTo(event.status, clock.now(), event.error?.code) }
            }

            is MeshEvent.QueueReported -> {
                // It says when there is room again. If that is lost, the next command finds out.
                val limit = settings.settings.first()[Defaults.CMD_TIMEOUT_SEC].seconds
                busyUntil.value = if (event.free > 0) null else clock.now() + limit
            }

            is MeshEvent.BluetoothReported -> {
                // If it is lost here, the collar says it again to whoever asks for it by radio.
                val pin = event.access.pin.takeIf { event.access.lock == BluetoothLock.OWN_PIN } ?: return
                pins.save(event.node, pin).logFailure()
            }

            else -> {
                // Ingestion stores it.
            }
        }
    }

    private suspend fun change(
        id: CommandRecordId,
        action: CommandRecord.() -> CommandRecord,
    ): Boolean =
        changing.withLock {
            val before = commands.find(id).logFailure().getOrNull() ?: return false
            val after = before.action()
            if (after.isFinished) sent.values.remove(id)
            after != before && commands.save(after).logFailure() is AppResult.Ok
        }

    private fun <T> AppResult<T>.logFailure(): AppResult<T> =
        also { if (it is AppResult.Err) logger.log(LogLevel.ERROR, TAG, "Could not store a command: ${it.error.code}") }

    private data class Situation(
        val unfinished: List<CommandRecord>,
        val isConnected: Boolean,
        val busyUntil: Instant?,
        val settings: AppSettings,
    )

    private companion object {
        const val TAG = "commands"
    }
}
