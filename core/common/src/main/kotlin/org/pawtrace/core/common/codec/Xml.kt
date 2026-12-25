package org.pawtrace.core.common.codec

public object Xml {
    private const val TAB = 0x9
    private const val LINE_FEED = 0xA
    private const val CARRIAGE_RETURN = 0xD

    /** The rest has no place in XML 1.0, not even escaped. */
    private val valid = listOf(0x20..0xD7FF, 0xE000..0xFFFD, 0x10000..0x10FFFF)

    /** What goes inside an element or an attribute so that it reads as [value]. */
    public fun text(value: String): String =
        buildString(value.length) {
            value.codePoints().forEach { point ->
                when {
                    point == '&'.code -> append("&amp;")
                    point == '<'.code -> append("&lt;")
                    point == '>'.code -> append("&gt;")
                    point == '"'.code -> append("&quot;")
                    isValid(point) -> appendCodePoint(point)
                }
            }
        }

    private fun isValid(point: Int) =
        point == TAB || point == LINE_FEED || point == CARRIAGE_RETURN || valid.any { point in it }
}
