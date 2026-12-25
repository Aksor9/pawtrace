package org.pawtrace.core.common.codec

import org.junit.jupiter.api.Test
import java.security.SecureRandom
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PasswordCipherTest {
    private val cipher = PasswordCipher(SecureRandom())
    private val sealed = cipher.seal("Luna".encodeToByteArray(), "jamón de montaña", "dogs 1")

    private fun with(
        kdf: String = sealed.kdf,
        iterations: Int = sealed.iterations,
        salt: ByteArray = sealed.salt,
        nonce: ByteArray = sealed.nonce,
    ) = SealedBytes(kdf, iterations, salt, nonce, sealed.data)

    @Test
    fun `it only opens with its password and in its place`() {
        assertContentEquals("Luna".encodeToByteArray(), cipher.open(sealed, "jamón de montaña", "dogs 1"))
        assertNull(cipher.open(sealed, "jamon de montana", "dogs 1"))
        assertNull(cipher.open(sealed, "jamón de montaña", "dogs 2"))
    }

    /** One keyboard writes the letter and its accent together, and another one apart. */
    @Test
    fun `the same password from another keyboard`() {
        assertContentEquals("Luna".encodeToByteArray(), cipher.open(sealed, "jamo\u0301n de montan\u0303a", "dogs 1"))
    }

    @Test
    fun `what somebody else has made can be wrong`() {
        assertNull(cipher.open(with(salt = ByteArray(0)), "jamón de montaña", "dogs 1"))
        assertNull(cipher.open(with(nonce = ByteArray(0)), "jamón de montaña", "dogs 1"))
        assertFalse(sealed.isUnknown)
        assertTrue(with(kdf = "scrypt").isUnknown)
        assertTrue(with(iterations = 0).isUnknown)
        assertTrue(with(iterations = Int.MAX_VALUE).isUnknown)
    }

    @Test
    fun `the parts of a file share their key`() {
        val writer = PasswordCipher(keepsKey = true)
        val parts = List(20) { writer.seal("Part $it".encodeToByteArray(), "jamón de montaña", "dogs 1") }
        assertEquals(1, parts.map { it.salt.toList() }.distinct().size)
        assertEquals(20, parts.map { it.nonce.toList() }.distinct().size, "GCM is only safe if it never repeats")

        val reader = PasswordCipher(keepsKey = true)
        parts.forEachIndexed { index, part ->
            assertEquals("Part $index", reader.open(part, "jamón de montaña", "dogs 1")?.decodeToString())
        }
        assertNull(reader.open(sealed, "jamón de montaña", "dogs 1"), "It is from another file")
    }
}
