package org.pawtrace.core.designsystem.format

import android.content.Context
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.command.CommandWait
import org.pawtrace.core.domain.mesh.CommandStatus
import kotlin.math.ceil
import kotlin.time.DurationUnit
import kotlin.time.Instant

/** How a command goes, in words (SDD §11.6). */
fun Context.commandText(
    report: CommandReport,
    now: Instant,
): String {
    val record = report.record
    val finishedAt = record.finishedAt
    return if (finishedAt == null || record.status == CommandStatus.ANSWERED) {
        statusText(report, now)
    } else {
        // An hour later, it says nothing about the collar now.
        getString(R.string.command_finished, momentText(finishedAt, now), statusText(report, now))
    }
}

private fun Context.statusText(
    report: CommandReport,
    now: Instant,
): String {
    val record = report.record
    return when (record.status) {
        CommandStatus.QUEUED -> waitText(report.wait, now)

        CommandStatus.SENT -> getString(R.string.command_sent)

        CommandStatus.ACKNOWLEDGED -> getString(record.type.confirmed)

        CommandStatus.ANSWERED -> getString(R.string.command_answered, momentText(record.finishedAt ?: now, now))

        CommandStatus.FAILED -> getString(record.failure)

        // It never left the phone, so it says nothing about the collar.
        CommandStatus.EXPIRED -> getString(record.sentAt.let { if (it == null) UNSENT else NO_ANSWER })
    }
}

/** Why a command is still in the phone (RF-ACT-04). */
private fun Context.waitText(
    wait: CommandWait?,
    now: Instant,
): String =
    when (wait) {
        null, CommandWait.Turn -> {
            getString(R.string.command_queued)
        }

        CommandWait.NoGateway -> {
            getString(R.string.command_waits_node)
        }

        CommandWait.GatewayBusy -> {
            getString(R.string.command_waits_room)
        }

        is CommandWait.Budget -> {
            val seconds = ceil((wait.until - now).toDouble(DurationUnit.SECONDS)).toInt().coerceAtLeast(1)
            resources.getQuantityString(
                R.plurals.command_waits_budget,
                wait.maxPerMinute,
                wait.maxPerMinute,
                seconds,
            )
        }
    }

private val CommandType.confirmed: Int
    get() =
        when (this) {
            CommandType.REQUEST_POSITION -> R.string.command_position_confirmed

            CommandType.RING -> R.string.command_ring_confirmed

            CommandType.READ_INTERVALS, CommandType.CHANGE_INTERVALS -> R.string.command_interval_confirmed

            CommandType.READ_ADMINISTRATORS,
            CommandType.ADD_ADMINISTRATOR,
            CommandType.REMOVE_ADMINISTRATOR,
            -> R.string.command_access_confirmed

            CommandType.READ_BLUETOOTH,
            CommandType.TURN_ON_BLUETOOTH,
            CommandType.TURN_OFF_BLUETOOTH,
            -> R.string.command_bluetooth_confirmed
        }

/** The errors that say something about a collar. The rest of them would only confuse. */
private val CommandRecord.failure: Int
    get() =
        listOf(AppError.NoPosition, AppError.NotAuthorized, AppError.NotConnected, AppError.AdministratorsFull)
            .find { it.code == errorCode }
            ?.message
            ?: R.string.command_failed

private val UNSENT = R.string.command_unsent
private val NO_ANSWER = R.string.command_no_answer
