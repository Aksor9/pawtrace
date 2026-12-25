package org.pawtrace.core.common.codec

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class CsvTest {
    @Test
    fun `a row has its cells and its line break`() =
        assertEquals("Luna,43.5,,true\r\n", Csv.row(listOf("Luna", 43.5, null, true)))

    private fun quoted(text: String) = "$QUOTE$text$QUOTE"

    @Test
    fun `what would break the table goes between quotes`() {
        assertEquals(quoted("Luna, la de Ana") + "\r\n", Csv.row(listOf("Luna, la de Ana")))
        assertEquals(quoted("a\nb") + "\r\n", Csv.row(listOf("a\nb")))
        assertEquals(quoted(quoted(quoted("Kira"))) + "\r\n", Csv.row(listOf(quoted("Kira"))))
    }

    @Test
    fun `a name is never a formula`() {
        assertEquals("'=1+1", Csv.text("=1+1"))
        assertEquals("'@SUM(A1)", Csv.text("@SUM(A1)"))
        assertEquals("Ñusta-2", Csv.text("Ñusta-2"))
        assertEquals("", Csv.text(""))
    }

    private companion object {
        const val QUOTE = '"'
    }
}
