package org.pawtrace.feature.settings.about

/**
 * Licenses come with lines for a terminal, which are too long for a phone or, with a large font, end anywhere.
 * This joins the lines of each paragraph again, and leaves alone the titles and the items of the lists.
 */
internal fun paragraphsOf(text: String): List<String> =
    text
        .lines()
        .map(String::trim)
        .filterNot { line -> line.length > 2 && line.all { it in RULERS } }
        .joinToString("\n")
        .trim()
        .split(BLANK_LINES)
        .filter(String::isNotEmpty)
        .map { joined(it.lines()) }

private fun joined(lines: List<String>): String =
    lines.zipWithNext().fold(lines.first()) { paragraph, (before, line) ->
        val isApart = before.length < SHORT_LINE || LIST_ITEM.matchesAt(line, 0)
        paragraph + (if (isApart) "\n" else " ") + line
    }

private const val RULERS = "-=*_"
private val BLANK_LINES = Regex("""\n{2,}""")

/** The last line of a paragraph can be shorter, but then nothing comes after it. */
private const val SHORT_LINE = 45
private val LIST_ITEM = Regex("""[-*•] |\(?[0-9a-z]{1,2}[.)] |Copyright """)
