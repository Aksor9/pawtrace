package org.pawtrace.core.meshsimulator

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** What the user asks the collars of a [Simulation], and what they do. */
internal class Orders(
    private val scenario: Scenario,
    private val collars: Map<NodeNum, Collar>,
    private val agenda: Agenda,
    private val packets: Packets,
    private val broadcasts: Broadcasts,
) {
    private val random = Random(scenario.seed.inv())

    fun requestPosition(
        command: CommandHandle,
        at: Duration,
    ) = answer(command, at, scenario.commandResponses.requestPosition) { collar, time ->
        val position = MeshEvent.PositionReceived(packets.position(collar, time))
        listOf(CommandStatus.ACKNOWLEDGED.of(command), position, CommandStatus.ANSWERED.of(command))
    }

    fun sendText(
        command: CommandHandle,
        at: Duration,
    ) = answer(command, at, scenario.commandResponses.sendText) { _, _ ->
        listOf(CommandStatus.ACKNOWLEDGED.of(command))
    }

    /** A collar that does not know the key of the gateway says that it will not. */
    fun administer(
        command: CommandHandle,
        order: CollarOrder,
        at: Duration,
    ) = answer(command, at, scenario.commandResponses.writeConfig) { collar, time ->
        if (!collar.obeys) {
            listOf(CommandStatus.FAILED.of(command, AppError.NotAuthorized))
        } else {
            when (val said = collar.carryOut(order, time)) {
                is AppResult.Ok -> listOf(said.value, CommandStatus.ANSWERED.of(command))
                is AppResult.Err -> listOf(CommandStatus.FAILED.of(command, said.error))
            }
        }
    }

    private fun Collar.carryOut(
        order: CollarOrder,
        at: Duration,
    ): AppResult<MeshEvent> =
        when (order) {
            is CollarOrder.ReadIntervals -> {
                AppResult.Ok(howItReports())
            }

            is CollarOrder.ChangeIntervals -> {
                if (order.canReplace(intervals)) change(this, order.intervals, at)
                AppResult.Ok(howItReports())
            }

            is CollarOrder.ReadAdministrators -> {
                AppResult.Ok(whomItObeys())
            }

            is CollarOrder.ChangeAdministrators -> {
                order.change(administrators).map {
                    obey(it)
                    whomItObeys()
                }
            }

            is CollarOrder.ReadBluetooth -> {
                AppResult.Ok(MeshEvent.BluetoothReported(num, bluetooth))
            }

            is CollarOrder.ChangeBluetooth -> {
                bluetooth = order.change(bluetooth)
                AppResult.Ok(MeshEvent.BluetoothReported(num, bluetooth))
            }
        }

    private fun Collar.howItReports() = MeshEvent.IntervalsReported(num, intervals, hasSmartBroadcast)

    private fun Collar.whomItObeys() = MeshEvent.AdministratorsReported(num, administrators)

    /** If it already works like that, it does not even restart. */
    private fun change(
        collar: Collar,
        intervals: TrackerIntervals,
        at: Duration,
    ) {
        if (intervals == collar.intervals) return
        collar.intervals = intervals
        broadcasts.startPositions(collar, at + collar.positionInterval)
    }

    /**
     * Changes the intervals or the administrators of a remote node, which is all that it understands.
     *
     * @return when the node accepts the change, or `null` if it never does.
     */
    fun writeConfig(
        node: NodeNum,
        changes: NodeConfiguration,
        at: Duration,
    ): Duration? {
        val response = scenario.commandResponses.writeConfig
        val time = at + response.delay()
        val succeeds = response.succeeds()
        val collar = collars[node]?.takeIf { succeeds && it.isHeardAt(time) && it.obeys } ?: return null
        agenda.add(time) {
            val before = collar.intervals
            val positionSec = changes.positionBroadcastSec ?: before.positionSec
            change(collar, TrackerIntervals(positionSec, changes.gpsUpdateSec ?: before.gpsSec), time)
            changes.administrators?.let(collar::obey)
            emptyList()
        }
        return time
    }

    private fun answer(
        command: CommandHandle,
        at: Duration,
        response: ResponseModel,
        reply: (Collar, Duration) -> List<MeshEvent>,
    ) {
        agenda.add(at) { listOf(Happening.Received(CommandStatus.SENT.of(command))) }
        val time = at + response.delay()
        val succeeds = response.succeeds()
        agenda.add(time) {
            val collar = collars[command.node]?.takeIf { succeeds && it.isHeardAt(time) }
            // The gateway repeats the packet, hears nothing and gives up.
            val events = collar?.let { reply(it, time) } ?: listOf(CommandStatus.EXPIRED.of(command))
            events.map(Happening::Received)
        }
    }

    private fun ResponseModel.delay(): Duration {
        val (min, max) = delaySec
        return (min + (max - min) * random.nextDouble()).seconds
    }

    private fun ResponseModel.succeeds() = random.nextDouble() < probability
}

private fun CommandStatus.of(
    command: CommandHandle,
    error: AppError? = null,
) = MeshEvent.CommandResult(command, this, error)
