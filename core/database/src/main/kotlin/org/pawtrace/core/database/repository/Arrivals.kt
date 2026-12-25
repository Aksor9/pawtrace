package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * The rows of a table in the order in which they arrive, each one only once. The first list can be empty.
 *
 * @param last the highest identity of all, or `null` without rows.
 * @param after reads those with a higher identity than this one, in order.
 */
internal fun <T> arrivals(
    last: Flow<Long?>,
    after: suspend (Long) -> List<T>,
    idOf: (T) -> Long,
): Flow<List<T>> =
    flow {
        var known: Long? = null
        last.collect { newest ->
            val rows = if ((newest ?: 0) > (known ?: 0)) after(known ?: 0) else emptyList()
            if (known == null || rows.isNotEmpty()) {
                known = rows.lastOrNull()?.let(idOf) ?: 0
                emit(rows)
            }
        }
    }
