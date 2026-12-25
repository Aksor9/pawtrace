package org.pawtrace.core.domain.command

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.seconds

class CommandRecordTest {
    private val later = Samples.START + 5.seconds

    /** The diagram of SDD §11.6. */
    private val transitions =
        mapOf(
            CommandStatus.QUEUED to setOf(CommandStatus.SENT, CommandStatus.EXPIRED),
            CommandStatus.SENT to
                setOf(
                    CommandStatus.ACKNOWLEDGED,
                    CommandStatus.ANSWERED,
                    CommandStatus.FAILED,
                    CommandStatus.EXPIRED,
                ),
            CommandStatus.ACKNOWLEDGED to setOf(CommandStatus.ANSWERED, CommandStatus.EXPIRED),
        )

    private fun command(
        status: CommandStatus,
        type: CommandType = CommandType.REQUEST_POSITION,
    ) = CommandRecord(
        CommandRecordId("1"),
        Samples.NODE,
        type,
        CommandPriority.USER,
        Samples.START,
        status,
        finishedAt = Samples.START.takeIf { status.isFinal },
    )

    @Test
    fun `only the transitions of the design are possible`() {
        for (from in CommandStatus.entries) {
            val possible = CommandStatus.entries.filter { command(from).moveTo(it, later).status != from }
            assertEquals(transitions[from].orEmpty(), possible.toSet(), "$from")
        }
    }

    @Test
    fun `it remembers when it was sent and when it ended`() {
        val sent = command(CommandStatus.QUEUED).moveTo(CommandStatus.SENT, later)
        assertEquals(later, sent.sentAt)
        assertNull(sent.finishedAt)
        val answered = sent.moveTo(CommandStatus.ANSWERED, later + 9.seconds)
        assertEquals(later to later + 9.seconds, answered.sentAt to answered.finishedAt)
        assertSame(answered, answered.moveTo(CommandStatus.EXPIRED, later + 60.seconds))
    }

    @Test
    fun `a failure keeps its reason`() {
        val failed = command(CommandStatus.SENT).moveTo(CommandStatus.FAILED, later, "CMD-002")
        assertEquals("CMD-002", failed.errorCode)
    }

    @ParameterizedTest
    @CsvSource("REQUEST_POSITION, false", "RING, true")
    fun `without an answer to wait for, the confirmation is the end`(
        type: CommandType,
        isFinished: Boolean,
    ) {
        val acknowledged = command(CommandStatus.SENT, type).moveTo(CommandStatus.ACKNOWLEDGED, later)
        assertEquals(isFinished, acknowledged.isFinished)
    }
}
