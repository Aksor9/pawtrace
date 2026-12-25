package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NodeBluetooth
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What the gateway knows of a collar that has just been set up. */
public data class CollarCheck(
    public val isHeard: Boolean = false,
    /** It has answered an order that only its administrators can give (RF-PRV-03). */
    public val obeys: Boolean = false,
    public val position: PositionFix? = null,
    /** The app does not wait any more. */
    public val isOver: Boolean = false,
    /** It has been told to turn it off, because the user wants to change the collars only by radio (RF-PRV-08). */
    public val leavesBluetooth: Boolean = false,
) {
    public val isComplete: Boolean get() = isHeard && obeys && position != null

    /** What to look at, or `null` if everything works or there is still time. */
    public val problem: CollarProblem?
        get() =
            when {
                !isOver || isComplete -> null
                !isHeard -> CollarProblem.NOT_HEARD
                !obeys -> CollarProblem.NO_ORDERS
                else -> CollarProblem.NO_POSITION
            }
}

/** From the worst one (UJ-02). */
public enum class CollarProblem {
    /** Off, out of reach, or in another channel. */
    NOT_HEARD,

    /** It does not have the key of the gateway, or it did not hear the order. */
    NO_ORDERS,

    /** It works, but its GPS does not know where it is yet, as usual indoors. */
    NO_POSITION,
}

/** Finds out through the mesh whether a collar works, and says it as it goes. */
public class MeshCheck(
    private val nodes: NodeRepository,
    private val positions: PositionRepository,
    private val commands: CommandRepository,
    private val scheduler: CommandScheduler,
    private val settings: SettingsRepository,
) {
    /**
     * @param since what was known of the [collar] before does not count.
     * @param leavesBluetooth turns it off even if the settings do not say it.
     */
    public fun run(
        collar: NodeNum,
        since: Instant,
        leavesBluetooth: Boolean = false,
    ): Flow<CollarCheck> =
        channelFlow {
            val last = MutableStateFlow(CollarCheck())
            val limit = settings.settings.first()[Defaults.PRV_CHECK_TIMEOUT_SEC].seconds
            withTimeoutOrNull(limit) { watch(collar, since, last) }
            val wantsRadio =
                leavesBluetooth || settings.settings.first()[Defaults.PRV_NODE_BLUETOOTH] == NodeBluetooth.DISABLED
            // Never before it obeys by radio, or nobody could change it again.
            val isOff = wantsRadio && last.value.obeys && turnOffBluetooth(collar)
            send(last.value.copy(isOver = true, leavesBluetooth = isOff))
        }

    private suspend fun turnOffBluetooth(collar: NodeNum): Boolean =
        scheduler.submit(collar, CommandType.TURN_OFF_BLUETOOTH) is AppResult.Ok

    private suspend fun ProducerScope<CollarCheck>.watch(
        collar: NodeNum,
        since: Instant,
        last: MutableStateFlow<CollarCheck>,
    ) = coroutineScope {
        launch { ask(collar, last) }
        known(collar, since)
            .onEach {
                last.value = it
                send(it)
            }.first { it.isComplete }
        coroutineContext.cancelChildren()
    }

    private fun known(
        collar: NodeNum,
        since: Instant,
    ): Flow<CollarCheck> =
        combine(
            nodes.nodes.map { all -> all.find { it.num == collar }?.lastHeardAt },
            positions.latestOf(collar),
            commands.lastAnswerAt(collar, CommandType.READ_INTERVALS),
        ) { heardAt, fix, answeredAt ->
            val obeys = answeredAt != null && answeredAt >= since
            val position = fix?.takeIf { it.receivedAt >= since }
            CollarCheck(obeys || position != null || (heardAt != null && heardAt >= since), obeys, position)
        }.distinctUntilChanged()

    /** First what only an administrator can ask, and then where it is, not to wait for its interval. */
    private suspend fun ask(
        collar: NodeNum,
        last: MutableStateFlow<CollarCheck>,
    ) {
        while (order(collar, CommandType.READ_INTERVALS)?.status != CommandStatus.ANSWERED) pause()
        while (last.value.position == null) {
            order(collar, CommandType.REQUEST_POSITION)
            pause()
        }
    }

    /** Until it ends. `null` if it could not even be stored. */
    private suspend fun order(
        collar: NodeNum,
        type: CommandType,
    ): CommandRecord? {
        val id = (scheduler.submit(collar, type) as? AppResult.Ok)?.value ?: return null
        return commands.latest(collar).map { all -> all.find { it.id == id } }.first { it == null || it.isFinished }
    }

    /** A refusal can come at once, and the mesh belongs to everyone. */
    private suspend fun pause() = delay(settings.settings.first()[Defaults.CMD_TIMEOUT_SEC].seconds)

    /** The gateway repeats what it heard while the phone was away, and only the time of the fix says when. */
    private val PositionFix.receivedAt: Instant
        get() = if (source == PositionSource.NODEDB) fixTime else rxTime
}
