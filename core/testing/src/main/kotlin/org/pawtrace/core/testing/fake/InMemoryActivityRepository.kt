package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.PendingActivity
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId

public class InMemoryActivityRepository(
    private val outings: InMemoryOutingRepository,
) : ActivityRepository {
    private class Entry(
        val activity: OutingActivity,
        val version: Int,
        val revision: Long,
    )

    private val entries = MutableStateFlow(emptyMap<OutingId, Entry>())

    /** The ones that are still true. */
    private val valid: Flow<Map<OutingId, Entry>> =
        combine(entries, outings.revisions, outings.outings) { entries, revisions, outings ->
            entries.filter { (id, entry) ->
                entry.revision == (revisions[id] ?: 0) && outings.any { it.id == id }
            }
        }

    override fun ofOuting(id: OutingId): Flow<OutingActivity?> = valid.map { it[id]?.activity }

    override fun ofSubject(id: SubjectId): Flow<List<AnimalOuting>> =
        combine(outings.outings, valid) { outings, valid ->
            outings
                .sortedByDescending { it.startedAt }
                .mapNotNull { outing ->
                    valid[outing.id]
                        ?.activity
                        ?.animals
                        ?.get(id)
                        ?.let { AnimalOuting(outing, it) }
                }
        }

    override fun pending(version: Int): Flow<List<PendingActivity>> =
        combine(outings.outings, valid, outings.revisions) { outings, valid, revisions ->
            outings
                .filter { !it.isActive && valid[it.id]?.version != version }
                .map { PendingActivity(it, revisions[it.id] ?: 0) }
        }

    override suspend fun save(
        pending: PendingActivity,
        activity: OutingActivity,
        version: Int,
    ): AppResult<Unit> {
        val id = pending.outing.id
        val isHere = outings.outings.first().any { it.id == id }
        if (!isHere || pending.revision != (outings.revisions.value[id] ?: 0)) {
            return AppResult.Err(AppError.NotFound("outing"))
        }
        entries.update { it + (id to Entry(activity, version, pending.revision)) }
        return DONE
    }
}
