package org.pawtrace.core.mesh.transport

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.mesh.transport.GattOperation.CONNECT
import org.pawtrace.core.mesh.transport.GattOperation.READ
import org.pawtrace.core.mesh.transport.GattOperation.SUBSCRIBE
import org.pawtrace.core.mesh.transport.GattOperation.WRITE
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class BleLinkTest {
    private val node = FakeNode()
    private val link = BleLink(DefaultProtocolProfile.value) { events, _ -> node.connect(events) }

    private val a = byteArrayOf(1)
    private val b = byteArrayOf(2, 2)
    private val c = byteArrayOf(3, 3, 3)

    private fun failNext(
        operation: GattOperation,
        vararg statuses: Int,
    ) {
        node.failures[operation] = ArrayDeque(statuses.toList())
    }

    private suspend fun failureOfOpening() = assertFailsWith<LinkException> { link.open() }.failure

    private fun TestScope.openAsync() = async { runCatching { link.open() } }

    private fun Result<Unit>.failure() = assertIs<LinkException>(exceptionOrNull()).failure

    @Test
    fun `it opens in the order that the node needs`() =
        runTest {
            link.open()
            assertEquals(listOf("CONNECT", "MTU", "SERVICES", "SUBSCRIBE", "READ"), node.calls)
            assertFalse(link.isPairing.value)
        }

    @Test
    fun `what was left of another connection is discarded`() =
        runTest {
            node.outbox += listOf(a, b)
            link.open()
            link.messages().test {
                expectNoEvents()
                node.publish(c)
                assertContentEquals(c, awaitItem())
                cancel()
            }
        }

    @Test
    fun `each notification reads until there is nothing left`() =
        runTest {
            link.open()
            link.messages().test {
                node.publish(a, b, c)
                assertContentEquals(a, awaitItem())
                assertContentEquals(b, awaitItem())
                assertContentEquals(c, awaitItem())
                expectNoEvents()
                node.publish(a)
                assertContentEquals(a, awaitItem())
                cancel()
            }
        }

    @Test
    fun `an answer is read even if its notification gets lost`() =
        runTest {
            link.open()
            link.messages().test {
                node.outbox += a
                link.send(b)
                assertContentEquals(a, awaitItem())
                cancel()
            }
            assertContentEquals(b, node.received.single())
        }

    @Test
    fun `a device without the service of the profile is not a node`() =
        runTest {
            node.isNode = false
            assertEquals(LinkFailure.NOT_A_NODE, failureOfOpening())
        }

    @Test
    fun `status 133 closes the connection, and it is worth trying again`() =
        runTest {
            node.silent += CONNECT
            val opening = openAsync()
            runCurrent()
            node.drop(status = 133)
            val error = assertIs<LinkException>(opening.await().exceptionOrNull())
            assertEquals(LinkFailure.UNREACHABLE, error.failure)
            assertEquals(133, error.status)
            assertTrue(error.failure.isRecoverable)
            link.close()
            assertEquals("CLOSE", node.calls.last())
        }

    @Test
    fun `a node that does not answer does not block the app`() =
        runTest {
            node.silent += CONNECT
            assertEquals(LinkFailure.TIMEOUT, failureOfOpening())
            assertEquals(10.seconds.inWholeMilliseconds, currentTime)
        }

    @Test
    fun `losing the node ends the messages with the reason`() =
        runTest {
            link.open()
            link.messages().test {
                node.drop(status = 8)
                val error = assertIs<LinkException>(awaitError())
                assertEquals(LinkFailure.LOST, error.failure)
                assertEquals(8, error.status)
            }
            assertEquals(LinkFailure.LOST, assertFailsWith<LinkException> { link.send(a) }.failure)
        }

    @Test
    fun `a read that fails ends the messages`() =
        runTest {
            link.open()
            failNext(READ, 133)
            link.messages().test {
                node.publish(a)
                assertEquals(133, assertIs<LinkException>(awaitError()).status)
            }
        }

    @Test
    fun `if Android stops answering, the messages also end`() =
        runTest {
            link.open()
            node.silent += WRITE
            val reading = async { runCatching { link.messages().collect {} } }
            assertEquals(LinkFailure.TIMEOUT, assertFailsWith<LinkException> { link.send(a) }.failure)
            assertEquals(LinkFailure.TIMEOUT, reading.await().failure())
        }

    @Test
    fun `it asks for the PIN when the node wants it`() =
        runTest {
            failNext(SUBSCRIBE, 5)
            link.open()
            assertEquals(
                listOf("CONNECT", "MTU", "SERVICES", "SUBSCRIBE", "PAIR", "SUBSCRIBE", "READ"),
                node.calls,
            )
        }

    @Test
    fun `it says that it is pairing for as long as the user needs`() =
        runTest {
            failNext(READ, 15)
            node.onPinRequest = {}
            val opening = openAsync()
            advanceTimeBy(5.minutes)
            assertTrue(link.isPairing.value)
            assertFalse(opening.isCompleted)
            node.finishPairing(isPaired = true)
            assertTrue(opening.await().isSuccess)
            assertFalse(link.isPairing.value)
        }

    @Test
    fun `it also waits when it is Android who asks for the PIN`() =
        runTest {
            node.silent += SUBSCRIBE
            val opening = openAsync()
            runCurrent()
            node.startPairing()
            advanceTimeBy(1.minutes)
            assertTrue(link.isPairing.value)
            node.finishPairing(isPaired = true)
            node.answer(SUBSCRIBE)
            assertTrue(opening.await().isSuccess)
            assertFalse("PAIR" in node.calls)
        }

    @Test
    fun `a wrong PIN has its own reason`() =
        runTest {
            failNext(READ, 5)
            node.onPinRequest = { node.finishPairing(isPaired = false) }
            val failure = failureOfOpening()
            assertEquals(LinkFailure.PAIRING_REJECTED, failure)
            assertFalse(failure.isRecoverable)
        }

    @Test
    fun `a wrong PIN is recognised if the node hangs up`() =
        runTest {
            node.silent += READ
            val whilePairing = openAsync()
            runCurrent()
            node.startPairing()
            node.drop(status = 19)
            assertEquals(LinkFailure.PAIRING_REJECTED, whilePairing.await().failure())
        }

    @Test
    fun `it does not ask twice for a PIN that Android has just rejected`() =
        runTest {
            node.silent += READ
            val opening = openAsync()
            runCurrent()
            node.startPairing()
            node.finishPairing(isPaired = false)
            node.answer(READ, status = 5)
            assertEquals(LinkFailure.PAIRING_REJECTED, opening.await().failure())
            assertFalse("PAIR" in node.calls)
        }

    @Test
    fun `an old pairing has its own reason`() =
        runTest {
            node.isPaired = true
            failNext(SUBSCRIBE, 137)
            assertEquals(LinkFailure.PAIRING_OUTDATED, failureOfOpening())
        }

    @Test
    fun `an old pairing is recognised if the node hangs up`() =
        runTest {
            node.isPaired = true
            node.silent += READ
            val opening = openAsync()
            runCurrent()
            node.drop(status = 61)
            assertEquals(LinkFailure.PAIRING_OUTDATED, opening.await().failure())
        }

    @Test
    fun `closing waits for the node to hang up`() =
        runTest {
            link.open()
            node.accepts = false
            val closing = launch { link.close() }
            runCurrent()
            assertEquals("DISCONNECT", node.calls.last())
            node.drop(status = 0)
            closing.join()
            assertEquals("CLOSE", node.calls.last())
            assertEquals(0, currentTime)
        }

    @Test
    fun `closing does not wait forever, and twice is the same as once`() =
        runTest {
            link.open()
            node.accepts = false
            link.close()
            assertEquals(10.seconds.inWholeMilliseconds, currentTime)
            link.close()
            assertEquals(1, node.calls.count { it == "CLOSE" })
        }

    @Test
    fun `closing while it opens stops it`() =
        runTest {
            node.silent += SUBSCRIBE
            val opening = openAsync()
            runCurrent()
            link.close()
            assertEquals(LinkFailure.LOST, opening.await().failure())
            assertEquals("CLOSE", node.calls.last())
        }
}
