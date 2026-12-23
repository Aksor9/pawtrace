package org.pawtrace.core.common

import org.junit.jupiter.api.Test
import java.util.Base64
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MaskingLoggerTest {
    private val masker = SecretMasker()
    private val records = mutableListOf<LogRecord>()
    private val logger = MaskingLogger(masker, records::add)

    @Test
    fun `a registered secret is never written, whatever carries it`() {
        masker.register("s3cret")
        logger.log(LogLevel.ERROR, "tag-s3cret", "key=s3cret", IllegalStateException("bad s3cret"))

        assertFalse(records.single().toString().contains("s3cret"))
        assertEquals("key=${SecretMasker.MASK}", records.single().message)
        assertContains(records.single().stackTrace.orEmpty(), "IllegalStateException")
    }

    @Test
    fun `binary keys are masked as hex and Base64`() {
        val key = ByteArray(16) { (it * 17 + 3).toByte() }
        masker.register(key)
        val forms =
            listOf(
                key.toHexString(),
                key.toHexString().uppercase(),
                Base64.getEncoder().encodeToString(key),
                Base64.getUrlEncoder().withoutPadding().encodeToString(key),
            )
        forms.forEach { assertFalse(masker.mask("psk $it").contains(it), it) }
    }

    @Test
    fun `a secret inside a longer one does not leave the rest visible`() {
        masker.register("abc")
        masker.register("abcdef")
        assertEquals(SecretMasker.MASK, masker.mask("abcdef"))
    }

    @Test
    fun `text without secrets is untouched and blank secrets are ignored`() {
        masker.register(" ")
        logger.log(LogLevel.INFO, "tag", "a normal message")
        assertEquals(LogRecord(LogLevel.INFO, "tag", "a normal message", null), records.single())
    }

    @Test
    fun `the masker does not reveal its secrets`() {
        masker.register("s3cret")
        assertEquals("SecretMasker(1 secrets)", masker.toString())
    }
}
