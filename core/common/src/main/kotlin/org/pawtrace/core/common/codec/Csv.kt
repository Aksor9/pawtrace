package org.pawtrace.core.common.codec

/** Tables that any spreadsheet reads ([RFC 4180](https://www.rfc-editor.org/rfc/rfc4180)). */
public object Csv {
    private const val QUOTE = '"'
    private val special = charArrayOf(',', QUOTE, '\r', '\n')

    /** What a spreadsheet takes as the start of a formula. */
    private val formula = charArrayOf('=', '+', '-', '@', '\t', '\r')

    /** With its line break. An empty cell is one that nobody knows. */
    public fun row(cells: List<Any?>): String =
        cells.joinToString(",", postfix = "\r\n") { quoted(it?.toString().orEmpty()) }

    /**
     * A text that people wrote, such as a name. A spreadsheet runs those that look like a formula, and the
     * names of a group come from somebody else.
     */
    public fun text(value: String): String = if (value.isNotEmpty() && value.first() in formula) "'$value" else value

    private fun quoted(cell: String) =
        if (cell.any { it in special }) "$QUOTE${cell.replace("$QUOTE", "$QUOTE$QUOTE")}$QUOTE" else cell
}
