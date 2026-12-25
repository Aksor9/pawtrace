package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.domain.repository.PositionPage
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId

/** @param isKnown whether an animal exists. The other fakes do not know it. */
public class InMemoryHistoryArchive(
    private val outings: InMemoryOutingRepository = InMemoryOutingRepository(),
    private val positions: InMemoryPositionRepository = InMemoryPositionRepository(),
    private val pageSize: Int = PAGE_SIZE,
    private val isKnown: (SubjectId) -> Boolean = { true },
) : HistoryArchive {
    override suspend fun outings(): AppResult<List<PastOuting>> = AppResult.Ok(outings.archive())

    override suspend fun positions(after: Long?): AppResult<PositionPage> {
        val start = after?.toInt() ?: 0
        val all = positions.all().filter { it.subjectId != null }
        val page = all.drop(start).take(pageSize)
        return AppResult.Ok(PositionPage(page, (start + page.size).toLong().takeIf { page.size == pageSize }))
    }

    override suspend fun addOutings(outings: List<PastOuting>): AppResult<Unit> {
        this.outings.add(
            outings.map { past ->
                past.copy(outing = with(past.outing) { copy(subjects = subjects.filter(isKnown).toSet()) })
            },
        )
        return AppResult.Ok(Unit)
    }

    override suspend fun addPositions(fixes: List<PositionFix>): AppResult<Unit> {
        val here = outings.archive().map { it.outing.id }
        positions.add(
            fixes
                .filter { fix -> fix.subjectId?.let(isKnown) == true }
                .map { fix -> fix.copy(outingId = fix.outingId?.takeIf { it in here }) },
        )
        return AppResult.Ok(Unit)
    }

    private companion object {
        const val PAGE_SIZE = 2
    }
}
