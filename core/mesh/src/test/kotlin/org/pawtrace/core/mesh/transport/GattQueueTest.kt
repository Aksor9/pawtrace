package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class GattQueueTest {
    private val isPairing = MutableStateFlow(false)
    private val queue = GattQueue(10.seconds, isPairing)
    private val started = mutableListOf<GattOperation>()

    private fun TestScope.enqueue(operation: GattOperation) =
        async { runCatching { queue.run(operation) { started.add(operation) } } }

    private fun Result<GattReply>.failure() = (exceptionOrNull() as LinkException).failure

    @Test
    fun `an operation waits for the previous one, in order`() =
        runTest {
            val read = enqueue(GattOperation.READ)
            val write = enqueue(GattOperation.WRITE)
            val another = enqueue(GattOperation.READ)
            runCurrent()
            assertEquals(listOf(GattOperation.READ), started)

            queue.reply(GattOperation.READ, GattReply(0, byteArrayOf(7)))
            runCurrent()
            assertContentEquals(byteArrayOf(7), read.await().getOrThrow().value)
            assertEquals(listOf(GattOperation.READ, GattOperation.WRITE), started)

            queue.reply(GattOperation.WRITE, GattReply(0))
            runCurrent()
            assertTrue(write.await().isSuccess)
            queue.reply(GattOperation.READ, GattReply(0))
            assertTrue(another.await().isSuccess)
        }

    @Test
    fun `the reply of another operation is ignored`() =
        runTest {
            val read = enqueue(GattOperation.READ)
            runCurrent()
            queue.reply(GattOperation.WRITE, GattReply(0))
            runCurrent()
            assertFalse(read.isCompleted)
            queue.reply(GattOperation.READ, GattReply(0))
            assertTrue(read.await().isSuccess)
            queue.reply(GattOperation.READ, GattReply(0))
        }

    @Test
    fun `without a reply it fails for good`() =
        runTest {
            val read = enqueue(GattOperation.READ)
            val write = enqueue(GattOperation.WRITE)
            assertEquals(LinkFailure.TIMEOUT, read.await().failure())
            assertEquals(10.seconds.inWholeMilliseconds, currentTime)
            assertEquals(LinkFailure.TIMEOUT, write.await().failure())
            assertEquals(listOf(GattOperation.READ), started)
        }

    @Test
    fun `the time to write the PIN does not count`() =
        runTest {
            val read = enqueue(GattOperation.READ)
            isPairing.value = true
            advanceTimeBy(2.minutes)
            assertFalse(read.isCompleted)
            isPairing.value = false
            advanceTimeBy(9.seconds)
            assertFalse(read.isCompleted)
            queue.reply(GattOperation.READ, GattReply(0))
            assertTrue(read.await().isSuccess)
        }

    @Test
    fun `an operation that nobody waits for still takes its turn`() =
        runTest {
            val abandoned = launch { queue.run(GattOperation.READ) { started.add(GattOperation.READ) } }
            runCurrent()
            abandoned.cancel()
            val write = enqueue(GattOperation.WRITE)
            runCurrent()
            assertEquals(listOf(GattOperation.READ), started)
            queue.reply(GattOperation.READ, GattReply(0))
            runCurrent()
            assertEquals(listOf(GattOperation.READ, GattOperation.WRITE), started)
            queue.reply(GattOperation.WRITE, GattReply(0))
            assertTrue(write.await().isSuccess)
        }

    @Test
    fun `losing the connection ends the current operation and the next ones`() =
        runTest {
            val read = enqueue(GattOperation.READ)
            runCurrent()
            queue.fail(LinkException(LinkFailure.LOST, status = 19))
            queue.fail(LinkException(LinkFailure.TIMEOUT))
            assertEquals(LinkFailure.LOST, read.await().failure())
            assertEquals(LinkFailure.LOST, enqueue(GattOperation.WRITE).await().failure())
            assertEquals(listOf(GattOperation.READ), started)
        }

    @Test
    fun `an operation that Android does not accept fails`() =
        runTest {
            val e = assertFailsWith<LinkException> { queue.run(GattOperation.READ) { false } }
            assertEquals(LinkFailure.LOST, e.failure)
        }

    @Test
    fun `losing the permission is not an unexpected error`() =
        runTest {
            val e =
                assertFailsWith<LinkException> {
                    queue.run(GattOperation.READ) { throw SecurityException("BLUETOOTH_CONNECT") }
                }
            assertEquals(LinkFailure.PERMISSION_REVOKED, e.failure)
        }
}
