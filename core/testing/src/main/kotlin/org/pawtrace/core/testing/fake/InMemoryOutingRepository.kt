package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Instant

/** @param positions those that a new outing can take. */
public class InMemoryOutingRepository(
    private val positions: InMemoryPositionRepository = InMemoryPositionRepository(),
) : OutingRepository {
    private val farthestById = MutableStateFlow(emptyMap<OutingId, Map<SubjectId, Double>>())
    private val byId = MutableStateFlow(emptyMap<OutingId, Outing>())
    private val gapsById = MutableStateFlow(emptyMap<OutingId, List<TrackingGap>>())

    override val active: Flow<Outing?> = byId.map { all -> all.values.find { it.isActive } }

    override val outings: Flow<List<Outing>> = byId.map { all -> all.values.sortedByDescending { it.startedAt } }

    internal fun archive(): List<PastOuting> =
        byId.value.values
            .sortedBy { it.startedAt }
            .map { PastOuting(it, farthestById.value[it.id].orEmpty(), gapsById.value[it.id].orEmpty()) }

    /** Those that are not here. */
    internal fun add(past: List<PastOuting>) =
        past.filter { it.outing.id !in byId.value }.forEach {
            byId.put(it.outing.id, it.outing)
            farthestById.put(it.outing.id, it.farthest)
            gapsById.put(it.outing.id, it.gaps)
        }

    override suspend fun start(outing: Outing): AppResult<Unit> =
        if (byId.value.values.any { it.isActive }) {
            AppResult.Err(AppError.OutingInProgress)
        } else {
            positions.addTo(outing)
            byId.put(outing.id, outing)
        }

    override suspend fun useGateway(
        id: OutingId,
        gateway: GatewayId,
    ): AppResult<Unit> =
        if (byId.value[id]?.isActive == true) {
            byId.edit(id, "outing") { it.copy(gatewayId = gateway) }
        } else {
            AppResult.Err(AppError.NotFound("outing"))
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

    override fun farthest(id: OutingId): Flow<Map<SubjectId, Double>> = farthestById.map { it[id].orEmpty() }

    override suspend fun noteDistance(
        id: OutingId,
        subject: SubjectId,
        distanceM: Double,
    ): AppResult<Unit> {
        if (subject !in byId.value[id]?.subjects.orEmpty()) return DONE
        val known = farthestById.value[id].orEmpty()
        return farthestById.put(id, known + (subject to maxOf(distanceM, known[subject] ?: 0.0)))
    }

    override fun gaps(id: OutingId): Flow<List<TrackingGap>> = gapsById.map { it[id].orEmpty() }

    override suspend fun openGap(
        id: OutingId,
        from: Instant,
    ): AppResult<Unit> =
        when {
            byId.value[id]?.isActive != true -> AppResult.Err(AppError.NotFound("outing"))
            gapsById.value[id].open() != null -> DONE
            else -> gapsById.put(id, gapsById.value[id].orEmpty() + TrackingGap(from))
        }

    override suspend fun closeGap(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit> {
        val open = gapsById.value[id].open() ?: return DONE
        return gapsById.edit(id, "gap") { it - open + open.copy(endedAt = maxOf(at, open.startedAt)) }
    }
}

private fun List<TrackingGap>?.open() = orEmpty().find { it.endedAt == null }
