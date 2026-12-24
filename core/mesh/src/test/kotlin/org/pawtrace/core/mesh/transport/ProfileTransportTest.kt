package org.pawtrace.core.mesh.transport

import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.TransportIdentity
import org.meshtastic.sdk.TransportState
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private class FakeLink(
    private val opening: suspend FakeLink.() -> Unit = {},
) : NodeLink {
    val incoming = Channel<ByteArray>(Channel.UNLIMITED)
    val sent = mutableListOf<List<Byte>>()
    var timesClosed = 0
    var sendFailure: LinkException? = null
    override val isPairing = MutableStateFlow(false)

    override suspend fun open() = opening()

    override fun messages() =
        flow<ByteArray> {
            while (true) emit(incoming.receive())
        }

    override suspend fun send(message: ByteArray) {
        sendFailure?.let { throw it }
        sent += message.toList()
    }

    override suspend fun wake(bytes: Int) {
        sent += List(bytes) { 0 }
    }

    override suspend fun close() {
        timesClosed++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileTransportTest {
    private val links = mutableListOf<FakeLink>()

    private fun transport(newLink: () -> FakeLink = ::FakeLink) =
        ProfileTransport(
            identity = TransportIdentity("test:1"),
            linkDropsOnRestartCommands = true,
            profile = DefaultProtocolProfile.value,
            newLink = { newLink().also(links::add) },
        )

    private fun frame(vararg bytes: Int) = Frame(bytes.map(Int::toByte).toByteArray().toByteString())

    private fun TransportState.failure() = assertIs<LinkException>(assertIs<TransportState.Error>(this).cause).failure

    @Test
    fun `it changes the frames of the SDK into messages and back`() =
        runTest {
            val transport = transport()
            transport.connect()
            transport.send(frame(0x94, 0xC3, 0, 2, 7, 8))
            transport.send(frame(0x94, 0x94, 0x94, 0x94))
            assertEquals(listOf(listOf<Byte>(7, 8), List<Byte>(4) { 0 }), links.single().sent.toList())

            transport.frames().test {
                links.single().incoming.send(ByteArray(300) { 1 })
                val bytes = awaitItem().bytes.toByteArray()
                assertContentEquals(frame(0x94, 0xC3, 1, 44, 1).bytes.toByteArray(), bytes.copyOf(5))
                assertEquals(304, bytes.size)
                cancel()
            }
        }

    @Test
    fun `the states follow the link, with the PIN in between`() =
        runTest {
            val pin = CompletableDeferred<Unit>()
            val transport =
                transport {
                    FakeLink {
                        isPairing.value = true
                        pin.await()
                        isPairing.value = false
                    }
                }
            transport.state.test {
                assertEquals(TransportState.Disconnected, awaitItem())
                launch { transport.connect() }
                assertEquals(TransportState.Connecting, awaitItem())
                assertEquals(TransportState.Bonding, awaitItem())
                pin.complete(Unit)
                val last = awaitItem().takeUnless { it == TransportState.Connecting } ?: awaitItem()
                assertEquals(TransportState.Connected, last)
                transport.disconnect()
                assertEquals(TransportState.Disconnected, awaitItem())
            }
            assertEquals(1, links.single().timesClosed)
        }

    @Test
    fun `if it can not open, it closes the link and says if it is worth trying again`() =
        runTest {
            for ((failure, isRecoverable) in listOf(
                LinkFailure.UNREACHABLE to true,
                LinkFailure.PAIRING_REJECTED to false,
            )) {
                val transport = transport { FakeLink { throw LinkException(failure) } }
                assertEquals(failure, assertFailsWith<LinkException> { transport.connect() }.failure)
                val state = assertIs<TransportState.Error>(transport.state.value)
                assertEquals(failure, state.failure())
                assertEquals(isRecoverable, state.recoverable)
                assertTrue(links.last().timesClosed > 0)
            }
        }

    @Test
    fun `each connection has a new link`() =
        runTest {
            val transport = transport()
            repeat(3) { transport.connect() }
            assertEquals(listOf(1, 1, 0), links.map(FakeLink::timesClosed))
            assertEquals(TransportState.Connected, transport.state.value)
        }

    @Test
    fun `cancelling the connection closes the link`() =
        runTest {
            val transport = transport { FakeLink { awaitCancellation() } }
            val connecting = launch { transport.connect() }
            runCurrent()
            connecting.cancel()
            connecting.join()
            assertEquals(TransportState.Disconnected, transport.state.value)
            assertTrue(links.single().timesClosed > 0)
        }

    @Test
    fun `disconnecting while it connects is not an error`() =
        runTest {
            val closed = CompletableDeferred<Unit>()
            val transport =
                transport {
                    FakeLink {
                        closed.await()
                        throw LinkException(LinkFailure.LOST)
                    }
                }
            val connecting = async { runCatching { transport.connect() } }
            runCurrent()
            transport.disconnect()
            closed.complete(Unit)
            assertTrue(connecting.await().isFailure)
            assertEquals(TransportState.Disconnected, transport.state.value)
        }

    @Test
    fun `losing the node is an error that closes the link`() =
        runTest {
            val transport = transport()
            transport.connect()
            transport.frames().test {
                links.single().incoming.close(LinkException(LinkFailure.LOST))
                assertIs<LinkException>(awaitError())
            }
            assertEquals(LinkFailure.LOST, transport.state.value.failure())
            assertEquals(1, links.single().timesClosed)
            assertFailsWith<LinkException> { transport.send(frame(0x94, 0xC3, 0, 1, 7)) }
            assertFailsWith<LinkException> { transport.frames().toList() }
        }

    @Test
    fun `a message that can not be sent is an error that closes the link`() =
        runTest {
            val transport = transport()
            transport.connect()
            links.single().sendFailure = LinkException(LinkFailure.TIMEOUT)
            assertFailsWith<LinkException> { transport.send(frame(0x94, 0xC3, 0, 1, 7)) }
            assertEquals(LinkFailure.TIMEOUT, transport.state.value.failure())
            assertEquals(1, links.single().timesClosed)
        }

    @Test
    fun `a handshake that stops fails, but not one that is only slow`() =
        runTest {
            val transport = transport()
            transport.connect()
            val reading = async { runCatching { transport.frames().collect {} } }
            repeat(12) {
                advanceTimeBy(14.seconds)
                links.single().incoming.send(byteArrayOf(1))
            }
            runCurrent()
            assertFalse(reading.isCompleted)
            reading.await()
            assertEquals(LinkFailure.HANDSHAKE_STALLED, transport.state.value.failure())
            assertEquals((12 * 14 + 12).seconds.inWholeMilliseconds, currentTime)
        }

    @Test
    fun `without messages, the handshake fails after the time of the profile`() =
        runTest {
            val transport = transport()
            transport.connect()
            assertFailsWith<LinkException> { transport.frames().collect {} }
            assertEquals(LinkFailure.HANDSHAKE_STALLED, transport.state.value.failure())
            assertEquals(15.seconds.inWholeMilliseconds, currentTime)
        }

    @Test
    fun `after the handshake, silence is normal`() =
        runTest {
            val transport = transport()
            transport.connect()
            val reading = launch { transport.frames().collect {} }
            runCurrent()
            transport.onHandshakeDone()
            advanceTimeBy(3600.seconds)
            assertTrue(reading.isActive)
            assertEquals(TransportState.Connected, transport.state.value)
            reading.cancel()
        }

    @Test
    fun `each connection has its own handshake`() =
        runTest {
            val transport = transport()
            transport.connect()
            transport.onHandshakeDone()
            transport.connect()
            assertFailsWith<LinkException> { transport.frames().collect {} }
            assertEquals(LinkFailure.HANDSHAKE_STALLED, transport.state.value.failure())
        }
}
