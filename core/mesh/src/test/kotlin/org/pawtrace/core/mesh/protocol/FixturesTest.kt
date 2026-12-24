package org.pawtrace.core.mesh.protocol

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals

/**
 * The files keep the bytes of the protocol as they are today, so that a new version of the SDK can not change
 * how they are read without anyone noticing. A new file is written to `build/fixtures`, to review and copy it.
 */
class FixturesTest {
    @Test
    fun `the captures say what their source says`() {
        val sources = mapOf("walk-2.7" to Fixtures.walk, "history-2.8" to Fixtures.history)
        val folder = File("build/fixtures").apply { mkdirs() }
        for ((name, messages) in sources) {
            val capture =
                Capture(
                    START,
                    messages.mapIndexed {
                        index,
                        message,
                        ->
                        Capture.Message(index * 100L, message)
                    },
                )
            File(folder, "$name.capture").writeText(capture.toString())
        }
        for ((name, messages) in sources) {
            assertEquals(
                messages.withoutIds(),
                Capture
                    .fixture(name)
                    .messages
                    .map { it.content }
                    .withoutIds(),
                name,
            )
        }
    }

    /** The numbers of the packets depend on the order in which the tests build them. */
    private fun List<org.meshtastic.proto.FromRadio>.withoutIds() =
        map { message ->
            val packet =
                message.packet
                    ?.newBuilder()
                    ?.apply { id = 0 }
                    ?.build()
            message.newBuilder().apply { this.packet = packet }.build()
        }
}
