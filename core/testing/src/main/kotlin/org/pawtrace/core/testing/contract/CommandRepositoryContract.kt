package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.model.NodeNum
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

private fun command(second: Int) =
    CommandRecord(
        CommandRecordId("$second"),
        Samples.NODE,
        CommandType.REQUEST_POSITION,
        CommandPriority.SEARCH,
        queuedAt = Samples.START + second.seconds,
    )

private fun CommandRecord.sent() = moveTo(CommandStatus.SENT, queuedAt + 1.seconds)

private fun CommandRecord.failed() = sent().moveTo(CommandStatus.FAILED, queuedAt + 2.seconds, "CMD-002")

/** An implementation whose storage needs the nodes to exist must create [Samples.NODE] first. */
public val CommandRepositoryContract: PortContract<CommandRepository> =
    PortContract {
        case("a command is stored whole, and can be replaced") { repository ->
            assertNull(repository.find(command(1).id).assertOk())
            repository.save(command(1)).assertOk()
            assertEquals(command(1), repository.find(command(1).id).assertOk())
            repository.save(command(1).failed()).assertOk()
            assertEquals(command(1).failed(), repository.find(command(1).id).assertOk())
        }
        case("the unfinished ones come first come, first served") { repository ->
            listOf(command(3), command(1).sent(), command(2).failed()).forEach { repository.save(it).assertOk() }
            assertEquals(listOf(command(1).sent(), command(3)), repository.unfinished.first())
        }
        case("the last one of each type of a node") { repository ->
            val ring = command(2).copy(type = CommandType.RING)
            listOf(command(3), ring, command(1).failed()).forEach { repository.save(it).assertOk() }
            assertEquals(setOf(command(3), ring), repository.latest(Samples.NODE).first().toSet())
            assertEquals(emptyList(), repository.latest(NodeNum(5)).first())
        }
        case("it remembers the last answer, although it failed later") { repository ->
            val type = CommandType.REQUEST_POSITION
            assertNull(repository.lastAnswerAt(Samples.NODE, type).first())
            val answered = command(1).sent().moveTo(CommandStatus.ANSWERED, Samples.START + 9.seconds)
            listOf(answered, command(20).failed()).forEach { repository.save(it).assertOk() }
            assertEquals(answered.finishedAt, repository.lastAnswerAt(Samples.NODE, type).first())
            assertNull(repository.lastAnswerAt(Samples.NODE, CommandType.RING).first())
            assertNull(repository.lastAnswerAt(NodeNum(5), type).first())
        }
        case("it remembers when it sent the last ones") { repository ->
            val commands = listOf(command(1).sent(), command(2).failed(), command(3).sent(), command(4))
            commands.forEach { repository.save(it).assertOk() }
            assertEquals(listOf(commands[2].sentAt, commands[1].sentAt), repository.lastSent(limit = 2).assertOk())
        }
    }
