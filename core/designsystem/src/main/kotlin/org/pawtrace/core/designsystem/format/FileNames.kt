package org.pawtrace.core.designsystem.format

import kotlin.time.Instant

/**
 * What to call a file about [name], with the day so that the next one has another name: "Luna-2026-03-14.gpx".
 * The user can write another one.
 */
fun fileName(
    name: String,
    at: Instant,
    extension: String,
): String {
    // The others mean something to Android, to Windows or to the web.
    val plain =
        name
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .trim()
            .replace(gaps, "-")
    return listOf(plain, at.toLocalDate().toString()).filter { it.isNotEmpty() }.joinToString("-") + ".$extension"
}

private val gaps = Regex(" +")
