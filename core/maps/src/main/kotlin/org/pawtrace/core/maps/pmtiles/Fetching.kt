package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map

/** Fetches some things at the same time and saves them one by one, as they arrive, until something fails. */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun <T, R> Flow<T>.fetchEach(
    concurrency: Int,
    fetch: suspend (T) -> AppResult<R>,
    save: suspend (T, R) -> AppResult<Unit>,
): AppResult<Unit> =
    flatMapMerge(concurrency) { item -> flow { emit(fetch(item).map { item to it }) } }
        .buffer(Channel.RENDEZVOUS) // They can be big, so they do not wait in memory.
        .map { result -> result.flatMap { (item, fetched) -> save(item, fetched) } }
        .firstOrNull { it is AppResult.Err }
        ?: AppResult.Ok(Unit)
