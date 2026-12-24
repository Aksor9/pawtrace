package org.pawtrace.core.maps.pmtiles

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/** How the decoders of this package say that a file is wrong. It never leaves the package: see [decoding]. */
internal class UnreadablePmtiles(
    val error: AppError,
    reason: String,
) : Exception(reason)

internal fun malformed(reason: String): Nothing = throw UnreadablePmtiles(AppError.MapFileDamaged, reason)

internal fun unsupported(reason: String): Nothing = throw UnreadablePmtiles(AppError.MapFileUnsupported, reason)

/** For the types that check their own values. */
internal inline fun <T> checked(build: () -> T): T =
    try {
        build()
    } catch (wrong: IllegalArgumentException) {
        malformed(wrong.message.orEmpty())
    }

internal inline fun <T> decoding(decode: () -> T): AppResult<T> =
    try {
        AppResult.Ok(decode())
    } catch (unreadable: UnreadablePmtiles) {
        AppResult.Err(unreadable.error)
    }
