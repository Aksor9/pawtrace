package org.pawtrace.core.domain.sharing

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QrTextTest {
    @Test
    fun `a document in a code`() {
        val document = """{"name":"Luna and Kira, two dogs"}""".repeat(20)
        val text = QrText.of(document)
        assertTrue(text.length < document.length / 4, "It is compressed: $text")
        assertEquals(document, QrText.read(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["", "https://example.org", "PAWTRACE1:", "PAWTRACE1:hello", "PAWTRACE1:BB8", "PAWTRACE2:BB8"],
    )
    fun `other codes`(text: String) {
        assertNull(QrText.read(text))
    }

    @Test
    fun `a code can not hide something huge`() {
        assertNull(QrText.read(QrText.of(" ".repeat(10_000_000))))
    }
}
