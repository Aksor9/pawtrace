package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class MeshPortTest {
    private val target = GatewayTarget.Simulated("walk")

    @Test
    fun `a command is followed by its handle until a final state`() =
        runTest {
            val gateway = FakeMeshGateway()
            gateway.connect(target, DefaultProtocolProfile.value)
            val command = assertIs<AppResult.Ok<CommandHandle>>(gateway.requestPosition(Samples.NODE)).value
            val results = async { gateway.events.take(2).toList() }
            runCurrent()
            gateway.events.emit(MeshEvent.CommandResult(command, CommandStatus.SENT))
            gateway.events.emit(MeshEvent.CommandResult(command, CommandStatus.ANSWERED))
            val received = results.await().map { assertIs<MeshEvent.CommandResult>(it) }
            assertEquals(listOf(command, command), received.map { it.command })
            assertEquals(listOf(false, true), received.map { it.status.isFinal })
        }

    @Test
    fun `only the outcomes of a command are final`() {
        val final = CommandStatus.entries.filter { it.isFinal }
        assertEquals(listOf(CommandStatus.ANSWERED, CommandStatus.FAILED, CommandStatus.EXPIRED), final)
    }

    @Test
    fun `a set of changes changes something`() {
        assertFailsWith<IllegalArgumentException> { ConfigChangeSet(NodeConfiguration()) }
        assertEquals(30, ConfigChangeSet(NodeConfiguration(gpsUpdateSec = 30)).values.gpsUpdateSec)
    }
}
