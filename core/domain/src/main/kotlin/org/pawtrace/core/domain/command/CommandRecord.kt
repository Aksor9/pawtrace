package org.pawtrace.core.domain.command

import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

/** Identifies a [CommandRecord]. */
@JvmInline
public value class CommandRecordId(
    public val value: String,
) {
    init {
        require(value.isNotBlank()) { "Blank identifier" }
    }
}

/** What the app can ask a collar to do (SDD §9.5). */
public enum class CommandType(
    /** The collar replies. Otherwise, everything is said when the mesh confirms that it has the packet. */
    public val expectsAnswer: Boolean,
    /** It reads what the collar has before it writes, to change nothing else. */
    private val isReadFirst: Boolean = false,
) {
    REQUEST_POSITION(expectsAnswer = true),
    RING(expectsAnswer = false),
    READ_INTERVALS(expectsAnswer = true),
    CHANGE_INTERVALS(expectsAnswer = true, isReadFirst = true),
    READ_ADMINISTRATORS(expectsAnswer = true),
    ADD_ADMINISTRATOR(expectsAnswer = true, isReadFirst = true),
    REMOVE_ADMINISTRATOR(expectsAnswer = true, isReadFirst = true),
    READ_BLUETOOTH(expectsAnswer = true),

    /** With a PIN of its own, if anyone could connect to it. */
    TURN_ON_BLUETOOTH(expectsAnswer = true, isReadFirst = true),
    TURN_OFF_BLUETOOTH(expectsAnswer = true, isReadFirst = true),
    ;

    /** How many packets the gateway sends, which is what it takes of the budget. */
    public val transmissions: Int get() = if (isReadFirst) 1 + 1 else 1
}

/** Who goes first when not everything can be sent at once, from the first to the last one. */
public enum class CommandPriority {
    /** Someone is looking for the animal. */
    SEARCH,
    USER,

    /** Nobody is waiting for it. */
    CONFIGURATION,
}

/**
 * A command from the moment that somebody asks for it (SDD §11.6). It is stored before it is sent, so the
 * app never loses the count of what it sends.
 */
public data class CommandRecord(
    public val id: CommandRecordId,
    public val node: NodeNum,
    public val type: CommandType,
    public val priority: CommandPriority,
    public val queuedAt: Instant,
    public val status: CommandStatus = CommandStatus.QUEUED,
    public val sentAt: Instant? = null,
    /** Nothing else is going to happen since then. */
    public val finishedAt: Instant? = null,
    /** Code of the error that made it fail, if the app knows it. */
    public val errorCode: String? = null,
    /** Of the administrator that it adds or removes. */
    public val key: PublicKey? = null,
) {
    /** It is waiting for its turn. */
    public val isQueued: Boolean get() = status == CommandStatus.QUEUED

    public val isFinished: Boolean get() = finishedAt != null

    /** The same command if it can not go from its status to [next]. */
    public fun moveTo(
        next: CommandStatus,
        at: Instant,
        errorCode: String? = null,
    ): CommandRecord {
        if (isFinished || !status.canBecome(next)) return this
        val isLast = next.isFinal || (next == CommandStatus.ACKNOWLEDGED && !type.expectsAnswer)
        return copy(
            status = next,
            sentAt = sentAt ?: at.takeIf { next == CommandStatus.SENT },
            finishedAt = at.takeIf { isLast },
            errorCode = errorCode,
        )
    }
}

private fun CommandStatus.canBecome(next: CommandStatus): Boolean =
    when (this) {
        CommandStatus.QUEUED -> next == CommandStatus.SENT || next == CommandStatus.EXPIRED
        CommandStatus.SENT -> next != CommandStatus.QUEUED && next != CommandStatus.SENT
        CommandStatus.ACKNOWLEDGED -> next == CommandStatus.ANSWERED || next == CommandStatus.EXPIRED
        CommandStatus.ANSWERED, CommandStatus.FAILED, CommandStatus.EXPIRED -> false
    }
