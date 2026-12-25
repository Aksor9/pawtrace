package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** From a list that only grows at the end, all of it, and then what it did not have before. */
internal fun <T> Flow<List<T>>.news(): Flow<List<T>> =
    flow {
        var known: Int? = null
        collect { all ->
            val news = all.drop(known ?: 0)
            if (known == null || news.isNotEmpty()) emit(news)
            known = all.size
        }
    }
