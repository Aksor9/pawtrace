package org.pawtrace.core.mesh.transport

import org.junit.Test
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FrameCodecTest {
    private val profile = DefaultProtocolProfile.value
    private val codec = FrameCodec(profile)

    private fun bytes(vararg values: Int) = values.map(Int::toByte).toByteArray()

    private fun List<ByteArray>.asLists() = map(ByteArray::toList)

    private val hello = bytes(1, 2, 3)
    private val long = ByteArray(300) { it.toByte() }

    @Test
    fun `a frame has the start bytes, the length and the message`() {
        assertContentEquals(bytes(0x94, 0xC3, 0, 3, 1, 2, 3), codec.encode(hello))
        assertContentEquals(bytes(0x94, 0xC3, 1, 44), codec.encode(long).copyOf(4))
    }

    @Test
    fun `the start bytes and the maximum size are those of the profile`() {
        val other = FrameCodec(profile.copy(frameStart = listOf(0x11, 0x22), maxFrameBytes = 64))
        assertContentEquals(bytes(0x11, 0x22, 0, 3, 1, 2, 3), other.encode(hello))
        assertContentEquals(bytes(0x11, 0x11), other.wakeBytes(2))
        assertEquals(listOf(hello.toList()), other.decode(codec.encode(hello) + other.encode(hello)).asLists())
        assertFailsWith<IllegalArgumentException> { other.encode(ByteArray(65)) }
        assertFailsWith<IllegalArgumentException> { other.encode(ByteArray(0)) }
    }

    @Test
    fun `several frames can arrive together`() {
        val received = codec.decode(codec.encode(hello) + codec.encode(long) + codec.encode(hello))
        assertEquals(listOf(hello, long, hello).asLists(), received.asLists())
    }

    @Test
    fun `a frame can be split at any point`() {
        val wire = codec.encode(hello) + codec.encode(long)
        for (cut in 0..wire.size) {
            val split = FrameCodec(profile)
            val received = split.decode(wire.copyOf(cut)) + split.decode(wire.copyOfRange(cut, wire.size))
            assertEquals(listOf(hello, long).asLists(), received.asLists(), "cut at $cut")
        }
    }

    @Test
    fun `a frame can arrive byte by byte`() {
        val received = codec.encode(long).flatMap { codec.decode(byteArrayOf(it)) }
        assertEquals(listOf(long).asLists(), received.asLists())
    }

    @Test
    fun `what is between frames is ignored`() {
        // Boot messages of the node, a lone start byte, a start without a frame and one with an impossible length.
        val garbage =
            listOf(
                "INFO | booting\r\n".toByteArray(),
                bytes(0x94),
                bytes(0x94, 0x94, 0x94),
                bytes(0x94, 0xC3),
                bytes(0x94, 0xC3, 0xFF, 0xFF),
                bytes(0x94, 0xC3, 0, 0),
            )
        for (noise in garbage) {
            val received = FrameCodec(profile).decode(codec.encode(hello) + noise + codec.encode(long))
            assertEquals(listOf(hello, long).asLists(), received.asLists(), "after ${noise.toList()}")
        }
    }

    @Test
    fun `no sequence of bytes breaks it`() {
        val random = Random(7)
        repeat(2000) {
            val noise =
                ByteArray(random.nextInt(64)) { if (random.nextBoolean()) 0x94.toByte() else random.nextInt().toByte() }
            codec.decode(noise).forEach { message -> assert(message.size in 1..profile.maxFrameBytes) }
        }
    }
}
