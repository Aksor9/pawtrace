package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Instant

/** @param positions those that a new outing can take. */
public class InMemoryOutingRepository(
    private val positions: InMemoryPositionRepository = InMemoryPositionRepository(),
) : OutingRepository {
    /** How many times has changed what the activity of each one depends on. */
    internal val revisions = MutableStateFlow(emptyMap<OutingId, Long>())
    private val byId = MutableStateFlow(emptyMap<OutingId, Outing>())
    private val gapsById = MutableStateFlow(emptyMap<OutingId, List<TrackingGap>>())

    override val active: Flow<Outing?> = byId.map { all -> all.values.find { it.isActive } }

    override val outings: Flow<List<Outing>> = byId.map { all -> all.values.sortedByDescending { it.startedAt } }

    internal fun archive(): List<PastOuting> =
        byId.value.values
            .sortedBy { it.startedAt }
            .map { PastOuting(it, gapsById.value[it.id].orEmpty()) }

    /** Those that are not here. */
    internal fun add(past: List<PastOuting>) =
        past.filter { it.outing.id !in byId.value }.forEach {
            byId.put(it.outing.id, it.outing)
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

    override suspend fun edit(outing: Outing): AppResult<Unit> {
        if (outing.cut != byId.value[outing.id]?.cut) touch(outing.id)
        return byId.edit(outing.id, "outing") { it.copy(name = outing.name, notes = outing.notes, cut = outing.cut) }
    }

    internal fun touch(id: OutingId) = revisions.update { it + (id to (it[id] ?: 0) + 1) }

    override suspend fun delete(id: OutingId): AppResult<Unit> = byId.delete(id, "outing")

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
