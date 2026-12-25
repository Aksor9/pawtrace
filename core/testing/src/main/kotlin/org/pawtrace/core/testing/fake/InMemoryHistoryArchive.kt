package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.HistoryPage
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserTrackPoint

/** @param isKnown whether an animal exists. The other fakes do not know it. */
public class InMemoryHistoryArchive(
    private val outings: InMemoryOutingRepository = InMemoryOutingRepository(),
    private val positions: InMemoryPositionRepository = InMemoryPositionRepository(),
    private val track: InMemoryUserTrackRepository = InMemoryUserTrackRepository(outings),
    private val pageSize: Int = PAGE_SIZE,
    private val isKnown: (SubjectId) -> Boolean = { true },
) : HistoryArchive {
    override suspend fun outings(): AppResult<List<PastOuting>> = AppResult.Ok(outings.archive())

    override suspend fun positions(after: Long?): AppResult<HistoryPage<PositionFix>> =
        page(positions.all().filter { it.subjectId != null }, after)

    override suspend fun userTrack(after: Long?): AppResult<HistoryPage<UserTrackPoint>> = page(track.all(), after)

    private fun <T> page(
        all: List<T>,
        after: Long?,
    ): AppResult<HistoryPage<T>> {
        val start = after?.toInt() ?: 0
        val page = all.drop(start).take(pageSize)
        return AppResult.Ok(HistoryPage(page, (start + page.size).toLong().takeIf { page.size == pageSize }))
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
        val known =
            fixes
                .filter { fix -> fix.subjectId?.let(isKnown) == true }
                .map { fix -> fix.copy(outingId = fix.outingId?.takeIf { it in here }) }
        positions.add(known)
        known.mapNotNull { it.outingId }.distinct().forEach(outings::touch)
        return AppResult.Ok(Unit)
    }

    override suspend fun addUserTrack(points: List<UserTrackPoint>): AppResult<Unit> {
        val here = outings.archive().map { it.outing.id }
        val known = points.filter { it.outingId in here }
        track.addAll(known)
        known.map { it.outingId }.distinct().forEach(outings::touch)
        return AppResult.Ok(Unit)
    }

    private companion object {
        const val PAGE_SIZE = 2
    }
}
