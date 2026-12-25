package org.pawtrace.core.domain.search

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId

/**
 * Makes the collars of the animals faster while someone looks for them (RF-ACT-05). Without saying which animal,
 * it is for all of them.
 */
public class SearchMode(
    private val animals: AnimalRecords,
    private val intervals: IntervalKeeper,
) {
    /** Fails if [start] would do nothing. */
    public suspend fun check(id: SubjectId? = null): AppResult<Unit> {
        val results = collarsOf(id).map { intervals.check(it) }
        return when {
            results.isEmpty() -> AppResult.Err(AppError.NotFound("collar"))
            results.any { it is AppResult.Ok } -> AppResult.Ok(Unit)
            else -> results.first()
        }
    }

    /** From now, also for those that already were. If one fails, the rest go on. */
    public suspend fun start(id: SubjectId? = null): AppResult<Unit> {
        val collars = collarsOf(id)
        return if (collars.isEmpty()) {
            AppResult.Err(AppError.NotFound("collar"))
        } else {
            collars.map { intervals.startSearch(it) }.firstError()
        }
    }

    /** The collars go back to their own pace. */
    public suspend fun stop(id: SubjectId? = null): AppResult<Unit> =
        collarsOf(id).map { intervals.stopSearch(it) }.firstError()

    private suspend fun collarsOf(id: SubjectId?): List<NodeNum> =
        animals.all
            .first()
            .filter { id == null || it.subject.id == id }
            .mapNotNull { it.tracker?.num }

    private fun List<AppResult<Unit>>.firstError(): AppResult<Unit> =
        filterIsInstance<AppResult.Err>().firstOrNull() ?: AppResult.Ok(Unit)
}
