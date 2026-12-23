package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

internal val DONE = AppResult.Ok(Unit)

internal fun <K, V> MutableStateFlow<Map<K, V>>.put(
    key: K,
    value: V,
): AppResult<Unit> {
    update { it + (key to value) }
    return DONE
}

internal fun <K, V> MutableStateFlow<Map<K, V>>.delete(
    key: K,
    what: String,
): AppResult<Unit> {
    if (key !in value) return AppResult.Err(AppError.NotFound(what))
    update { it - key }
    return DONE
}

/** Replaces an existing value. */
internal fun <K, V> MutableStateFlow<Map<K, V>>.edit(
    key: K,
    what: String,
    change: (V) -> V,
): AppResult<Unit> {
    val current = value[key] ?: return AppResult.Err(AppError.NotFound(what))
    return put(key, change(current))
}
