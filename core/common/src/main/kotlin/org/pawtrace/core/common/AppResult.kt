package org.pawtrace.core.common

/** Outcome of an operation that can fail. Exceptions never cross layers (SDD §8.5). */
public sealed interface AppResult<out T> {
    public data class Ok<out T>(
        public val value: T,
    ) : AppResult<T>

    public data class Err(
        public val error: AppError,
    ) : AppResult<Nothing>
}

/** Transforms the value of an [AppResult.Ok]; an [AppResult.Err] passes through. */
public inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
    when (this) {
        is AppResult.Ok -> AppResult.Ok(transform(value))
        is AppResult.Err -> this
    }

/** Chains another operation that can fail; an [AppResult.Err] passes through. */
public inline fun <T, R> AppResult<T>.flatMap(transform: (T) -> AppResult<R>): AppResult<R> =
    when (this) {
        is AppResult.Ok -> transform(value)
        is AppResult.Err -> this
    }

/** Replaces an error with a value. */
public inline fun <T> AppResult<T>.recover(transform: (AppError) -> T): AppResult<T> =
    when (this) {
        is AppResult.Ok -> this
        is AppResult.Err -> AppResult.Ok(transform(error))
    }

/** The value, or `null` on error. */
public fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Ok)?.value
