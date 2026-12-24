package org.pawtrace.core.mesh.protocol

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.FromRadio
import kotlin.time.Instant

/**
 * What a node sent in one connection. In text, one line for each message: milliseconds since the start and
 * the `FromRadio` in Base64. The lines with `#` are comments, except the one that says when it started.
 */
internal class Capture(
    val startedAt: Instant,
    val messages: List<Message>,
) {
    class Message(
        val atMs: Long,
        val content: FromRadio,
    )

    /** What the node sends as an answer to the first request, to the second one, and by itself. */
    val parts: List<List<FromRadio>>
        get() {
            val all = messages.map { it.content }
            val ends = all.indices.filter { all[it].config_complete_id != null }.map { it + 1 }
            return (listOf(0) + ends + all.size).zipWithNext(all::subList)
        }

    override fun toString() =
        buildString {
            appendLine(START + startedAt)
            for (message in messages) {
                val bytes = FromRadio.ADAPTER.encode(message.content).toByteString()
                appendLine("${message.atMs} ${bytes.base64()}")
            }
        }

    companion object {
        private const val START = "# started "

        fun parse(text: String): Capture {
            val lines = text.lines().filter { it.isNotBlank() }
            return Capture(
                startedAt = Instant.parse(lines.first { it.startsWith(START) }.removePrefix(START)),
                messages =
                    lines.filter { !it.startsWith("#") }.map { line ->
                        val (time, content) = line.split(" ")
                        Message(time.toLong(), FromRadio.ADAPTER.decode(content.decodeBase64()!!))
                    },
            )
        }

        fun fixture(name: String): Capture =
            parse(checkNotNull(Capture::class.java.getResource("/fixtures/$name.capture")) { name }.readText())
    }
}
