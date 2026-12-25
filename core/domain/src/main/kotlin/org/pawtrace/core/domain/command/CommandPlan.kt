package org.pawtrace.core.domain.command

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Why a command is still in the queue. The user has to know it (RF-ACT-04). */
public sealed interface CommandWait {
    /** There is no connection with the gateway. */
    public data object NoGateway : CommandWait

    /** The gateway has no room for more packets. */
    public data object GatewayBusy : CommandWait

    /** The app has already sent all that it can in one minute. */
    public data class Budget(
        public val until: Instant,
        public val maxPerMinute: Int,
    ) : CommandWait

    /** Others go first. */
    public data object Turn : CommandWait
}

/** How a command goes. */
public data class CommandReport(
    public val record: CommandRecord,
    /** Why it is still in the queue. */
    public val wait: CommandWait? = null,
)

/** What decides if something can be sent now. */
internal data class SendingConditions(
    val isConnected: Boolean,
    /** The gateway said that it was full. After this moment, what it said is too old. */
    val busyUntil: Instant?,
    /** When the last packets were sent, the newest one first. At least [maxPerMinute], if there are. */
    val sentAt: List<Instant>,
    val maxPerMinute: Int,
    val timeout: Duration,
)

/** What to do now with the commands that have not finished. */
internal data class CommandPlan(
    val next: CommandRecord?,
    val waits: Map<CommandRecordId, CommandWait>,
    /** They have waited too long, in the queue or for an answer. */
    val expired: List<CommandRecord>,
    /** When something can change without anything new. */
    val lookAgainAt: Instant?,
)

internal fun List<CommandRecord>.plan(
    conditions: SendingConditions,
    now: Instant,
): CommandPlan {
    val (expired, alive) = partition { it.deadline(conditions.timeout) <= now }
    val queue = alive.filter { it.isQueued }.sortedWith(compareBy({ it.priority }, { it.queuedAt }))
    val obstacle = conditions.obstacle(queue.firstOrNull()?.type?.transmissions ?: 0, now)
    val waits =
        queue.mapIndexedNotNull { index, command ->
            (obstacle ?: CommandWait.Turn.takeIf { index > 0 })?.let { command.id to it }
        }
    val moments = alive.map { it.deadline(conditions.timeout) } + listOfNotNull(obstacle?.end(conditions))
    return CommandPlan(
        next = queue.firstOrNull().takeIf { obstacle == null },
        waits = waits.toMap(),
        expired = expired,
        lookAgainAt = moments.minOrNull(),
    )
}

/** Each transmission takes one of the [SendingConditions.maxPerMinute] tokens, and gives it back a minute later. */
private fun SendingConditions.obstacle(
    transmissions: Int,
    now: Instant,
): CommandWait? {
    // With a very small budget, a command that needs more goes when there is nothing else.
    val needed = transmissions.coerceIn(1, maxPerMinute)
    // If the clock of the phone went back, what is in the future says nothing.
    val nextToken = sentAt.filter { it <= now }.getOrNull(maxPerMinute - needed)?.plus(1.minutes)
    return when {
        !isConnected -> CommandWait.NoGateway
        busyUntil != null && now < busyUntil -> CommandWait.GatewayBusy
        nextToken != null && now < nextToken -> CommandWait.Budget(nextToken, maxPerMinute)
        else -> null
    }
}

private fun CommandWait.end(conditions: SendingConditions): Instant? =
    when (this) {
        is CommandWait.Budget -> until
        CommandWait.GatewayBusy -> conditions.busyUntil
        CommandWait.NoGateway, CommandWait.Turn -> null
    }

private fun CommandRecord.deadline(timeout: Duration): Instant = (sentAt ?: queuedAt) + timeout
