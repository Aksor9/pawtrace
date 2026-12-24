package org.pawtrace.e2e

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * A gateway in the network of the phone that answers the handshake with what a real node said, from the
 * [capture] of the tests of `:core:mesh`. It only listens after that.
 */
class RecordedGateway(
    capture: InputStream,
) : AutoCloseable {
    /** What the node said, in groups that end where the node said that it had finished. */
    private val stages: List<List<ByteArray>>
    private val server = ServerSocket(0, 1, InetAddress.getByName(HOST))
    private val completed = AtomicInteger()

    val port: Int get() = server.localPort

    /** How many times a phone has finished the handshake. */
    val handshakes: Int get() = completed.get()

    init {
        val groups = mutableListOf(mutableListOf<ByteArray>())
        for (line in capture.bufferedReader().readLines().filterNot { it.isBlank() || it.startsWith("#") }) {
            val message = Base64.getDecoder().decode(line.substringAfter(' '))
            groups.last() += message
            if (message.first() == CONFIG_COMPLETE) groups += mutableListOf<ByteArray>()
        }
        stages = groups
        thread(isDaemon = true) { ignoringTheEnd { while (true) answer(server.accept()) } }
    }

    private fun answer(phone: Socket) {
        thread(isDaemon = true) {
            phone.use { ignoringTheEnd { converse(it) } }
        }
    }

    private fun converse(phone: Socket) {
        val input = DataInputStream(phone.getInputStream())
        var stage = 0
        while (true) {
            // The phone sends some bytes before the first frame, to wake the node up.
            var previous = 0
            var current = input.readUnsignedByte()
            while (previous != FRAME_START || current != FRAME_SECOND) {
                previous = current
                current = input.readUnsignedByte()
            }
            val message = ByteArray(input.readUnsignedShort()).also(input::readFully)
            if (message.firstOrNull() == WANT_CONFIG && stage < STAGES) {
                stages[stage].forEach { phone.send(it) }
                if (++stage == STAGES) completed.incrementAndGet()
            }
        }
    }

    private fun Socket.send(message: ByteArray) {
        val header =
            byteArrayOf(FRAME_START.toByte(), FRAME_SECOND.toByte(), (message.size shr Byte.SIZE_BITS).toByte())
        getOutputStream().write(header + message.size.toByte() + message)
    }

    override fun close() = server.close()

    private fun ignoringTheEnd(block: () -> Unit) =
        try {
            block()
        } catch (_: EOFException) {
            // The phone left.
        } catch (_: SocketException) {
            // The phone left, or the test is over.
        }

    companion object {
        const val HOST = "127.0.0.1"

        /** The settings, and then the nodes. */
        private const val STAGES = 2
        private const val FRAME_START = 0x94
        private const val FRAME_SECOND = 0xC3

        /** The first byte of `want_config_id` in a `ToRadio`, and of `config_complete_id` in a `FromRadio`. */
        private const val WANT_CONFIG: Byte = 0x18
        private const val CONFIG_COMPLETE: Byte = 0x38
    }
}
