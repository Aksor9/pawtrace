package org.pawtrace.core.common.codec

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Base45Test {
    /** The examples of RFC 9285. */
    @ParameterizedTest
    @CsvSource("AB,BB8", "Hello!!,%69 VD92EX0", "base-45,UJCLQE7W581", "ietf!,QED8WEX0")
    fun `bytes as text that a code stores well`(
        text: String,
        encoded: String,
    ) {
        assertEquals(encoded, Base45.encode(text.encodeToByteArray()))
        assertEquals(text, Base45.decode(encoded)?.decodeToString())
    }

    @Test
    fun `any bytes come back`() {
        val random = Random(1)
        repeat(200) { size ->
            val bytes = random.nextBytes(size)
            assertContentEquals(bytes, Base45.decode(Base45.encode(bytes)))
        }
    }

    /** The last ones are too big for their bytes. */
    @ParameterizedTest
    @ValueSource(strings = ["bb8", "BB8!", "A", "BB8A", ":::", "::"])
    fun `what is not a code is nothing`(text: String) {
        assertNull(Base45.decode(text))
    }
}
