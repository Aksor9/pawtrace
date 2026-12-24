package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Instant

public class InMemoryOutingRepository : OutingRepository {
    private val byId = MutableStateFlow(emptyMap<OutingId, Outing>())
    private val gapsById = MutableStateFlow(emptyMap<OutingId, List<TrackingGap>>())

    override val active: Flow<Outing?> = byId.map { all -> all.values.find { it.isActive } }

    override val outings: Flow<List<Outing>> = byId.map { all -> all.values.sortedByDescending { it.startedAt } }

    override suspend fun start(outing: Outing): AppResult<Unit> =
        if (byId.value.values.any { it.isActive }) {
            AppResult.Err(AppError.OutingInProgress)
        } else {
            byId.put(outing.id, outing)
        }

    override suspend fun finish(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit> =
        if (byId.value[id]?.isActive == true) {
            closeGap(id, at)
            byId.edit(id, "outing") { it.copy(endedAt = at) }
        } else {
            AppResult.Err(AppError.NotFound("outing"))
        }

    override suspend fun delete(id: OutingId): AppResult<Unit> = byId.delete(id, "outing")

    override fun gaps(id: OutingId): Flow<List<TrackingGap>> = gapsById.map { it[id].orEmpty() }

    override suspend fun openGap(
        id: OutingId,
        from: Instant,
    ): AppResult<Unit> =
        when {
            byId.value[id]?.isActive != true -> AppResult.Err(AppError.NotFound("outing"))
            openGapOf(id) != null -> DONE
            else -> gapsById.put(id, gapsById.value[id].orEmpty() + TrackingGap(from))
        }

    override suspend fun closeGap(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit> {
        val open = openGapOf(id) ?: return DONE
        return gapsById.edit(id, "gap") { it - open + open.copy(endedAt = maxOf(at, open.startedAt)) }
    }

    private fun openGapOf(id: OutingId) = gapsById.value[id].orEmpty().find { it.endedAt == null }
}
