package org.pawtrace.core.common.codec

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class XmlTest {
    @Test
    fun `the marks of XML are escaped`() =
        assertEquals("Tom &amp; &quot;Jerry&quot; &lt;3&gt;", Xml.text("Tom & \"Jerry\" <3>"))

    @Test
    fun `accents and emoji stay as they are`() = assertEquals("Ñusta 🐐\n", Xml.text("Ñusta 🐐\n"))

    @Test
    fun `what XML can not have is left out`() = assertEquals("ab", Xml.text("a\u0000\u001B\uFFFF\uD800b"))
}
