package org.pawtrace.core.mesh.transport

import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** With real sockets of this computer, so the time is also real. */
class TcpLinkTest {
    private val profile = DefaultProtocolProfile.value.copy(frameStart = listOf(0x11, 0x22))
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val codec = FrameCodec(profile)
    private val link = linkTo(server.localPort)

    private fun linkTo(port: Int) =
        TcpLink(GatewayTarget.Tcp(server.inetAddress.hostAddress!!, port), profile, Dispatchers.IO)

    @After
    fun close() = server.close()

    private suspend fun open(): Socket {
        link.open()
        return server.accept()
    }

    private fun Socket.write(bytes: ByteArray) = getOutputStream().write(bytes)

    @Test
    fun `messages travel in frames of the profile`() =
        runBlocking {
            val node = open()
            link.wake(4)
            link.send(byteArrayOf(7, 8))
            val expected = byteArrayOf(0x11, 0x11, 0x11, 0x11, 0x11, 0x22, 0, 2, 7, 8)
            assertContentEquals(expected, node.getInputStream().readNBytes(expected.size))

            node.write("booting".toByteArray() + codec.encode(byteArrayOf(1, 2, 3)))
            assertContentEquals(byteArrayOf(1, 2, 3), link.messages().first())
        }

    @Test
    fun `a node that hangs up ends the messages`() =
        runBlocking {
            val node = open()
            link.messages().test {
                node.close()
                assertEquals(LinkFailure.LOST, assertIs<LinkException>(awaitError()).failure)
            }
        }

    @Test
    fun `nobody listens in that address`() =
        runBlocking {
            val free = ServerSocket(0).use { it.localPort }
            val e = assertFailsWith<LinkException> { linkTo(free).open() }
            assertEquals(LinkFailure.UNREACHABLE, e.failure)
            assertTrue(e.failure.isRecoverable)
        }

    @Test
    fun `closing ends whoever is reading`() =
        runBlocking {
            open()
            val reading = async { runCatching { link.messages().collect {} } }
            link.close()
            link.close()
            assertEquals(LinkFailure.LOST, assertIs<LinkException>(reading.await().exceptionOrNull()).failure)
            assertEquals(LinkFailure.LOST, assertFailsWith<LinkException> { link.send(byteArrayOf(1)) }.failure)
        }

    @Test
    fun `cancelling does not wait for the node`() =
        runBlocking {
            open()
            val reading = launch(Dispatchers.IO) { link.messages().collect {} }
            reading.cancelAndJoin()
        }
}
