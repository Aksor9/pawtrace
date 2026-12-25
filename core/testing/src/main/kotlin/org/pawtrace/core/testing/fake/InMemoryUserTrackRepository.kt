package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint

public class InMemoryUserTrackRepository(
    private val outings: InMemoryOutingRepository,
) : UserTrackRepository {
    private val points = MutableStateFlow(emptyList<UserTrackPoint>())

    override fun ofOuting(id: OutingId): Flow<List<UserLocation>> =
        combine(points, outings.outings) { all, outings ->
            val own = all.filter { point -> point.outingId == id && outings.any { it.id == id } }
            own.map { it.location }.sortedBy { it.time }
        }

    override fun arrivals(id: OutingId): Flow<List<UserLocation>> =
        points.map { all -> all.filter { it.outingId == id }.map { it.location } }.news()

    override suspend fun add(point: UserTrackPoint): AppResult<Unit> {
        if (outings.outings.first().none { it.id == point.outingId }) return AppResult.Err(AppError.NotFound("outing"))
        addAll(listOf(point))
        return DONE
    }

    internal fun all(): List<UserTrackPoint> = points.value

    internal fun addAll(new: List<UserTrackPoint>) =
        points.update { all -> (all + new.map(::stored)).distinctBy { it.outingId to it.location.time } }

    private fun stored(point: UserTrackPoint) = point.copy(location = point.location.copy(speedMps = null))
}
