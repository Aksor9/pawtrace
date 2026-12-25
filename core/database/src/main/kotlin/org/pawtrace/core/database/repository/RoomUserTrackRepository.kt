package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint

internal class RoomUserTrackRepository(
    private val database: PawTraceDatabase,
) : UserTrackRepository {
    private val dao = database.userTracks()

    override fun ofOuting(id: OutingId): Flow<List<UserLocation>> =
        dao.observe(id.value).distinctUntilChanged().map { rows -> rows.map { it.toModel().location } }

    override fun arrivals(id: OutingId): Flow<List<UserLocation>> =
        arrivals(dao.observeLast(id.value), { dao.after(id.value, after = it) }, { it.id })
            .map { rows -> rows.map { it.toModel().location } }

    override suspend fun add(point: UserTrackPoint): AppResult<Unit> =
        database.write("add user track") {
            if (database.outings().find(point.outingId.value) != null) {
                dao.add(listOf(point.toEntity()))
                DONE
            } else {
                notFound("outing")
            }
        }
}
