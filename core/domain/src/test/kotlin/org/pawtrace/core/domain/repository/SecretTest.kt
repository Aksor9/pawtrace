package org.pawtrace.core.domain.repository

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class SecretTest {
    @Test
    fun `a secret does not appear in its text form`() {
        assertFalse("1234" in Secret("1234").toString())
        assertFalse("1234" in listOf(Secret("1234")).toString())
    }

    @Test
    fun `nobody can change a secret from outside`() {
        val bytes = byteArrayOf(1, 2, 3)
        val secret = Secret(bytes)
        bytes[0] = 9
        secret.reveal()[1] = 9
        assertContentEquals(byteArrayOf(1, 2, 3), secret.reveal())
    }

    @Test
    fun `secrets are equal by content`() {
        assertEquals(Secret("abc"), Secret("abc".encodeToByteArray()))
        assertEquals(Secret("abc").hashCode(), Secret("abc").hashCode())
        assertNotEquals(Secret("abc"), Secret("abd"))
        assertEquals("abc", Secret("abc").revealText())
    }

    @Test
    fun `a secret needs a name`() {
        assertFailsWith<IllegalArgumentException> { SecretName(" ") }
    }
}
