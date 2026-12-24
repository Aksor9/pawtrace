package org.pawtrace.core.database.repository

import android.database.SQLException
import androidx.room3.withWriteTransaction
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase

internal val DONE = AppResult.Ok(Unit)

internal fun notFound(what: String) = AppResult.Err(AppError.NotFound(what))

/** [DONE] if a query changed something. */
internal fun Int.orNotFound(what: String): AppResult<Unit> = if (this > 0) DONE else notFound(what)

/** Turns the exceptions of the database into errors, so that they do not leave this module. */
internal suspend fun <T> guarded(
    operation: String,
    block: suspend () -> AppResult<T>,
): AppResult<T> =
    try {
        block()
    } catch (_: SQLException) {
        // Its message can carry data of the user, so only the operation is reported.
        AppResult.Err(AppError.Storage(operation))
    }

/** Runs [block] in one transaction: everything is written, or nothing is. */
internal suspend fun <T> PawTraceDatabase.write(
    operation: String,
    block: suspend () -> AppResult<T>,
): AppResult<T> = guarded(operation) { withWriteTransaction { block() } }
