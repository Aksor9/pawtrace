package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker

internal class RoomPlaceRepository(
    private val database: PawTraceDatabase,
) : PlaceRepository {
    private val dao = database.places()

    override val geofences: Flow<List<Geofence>> =
        dao.observeGeofences().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override val markers: Flow<List<UserMarker>> =
        dao.observeMarkers().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun saveGeofences(geofences: List<Geofence>): AppResult<Unit> =
        database.write("save zones") {
            dao.upsert(geofences.map { it.toEntity() })
            DONE
        }

    override suspend fun saveMarker(marker: UserMarker): AppResult<Unit> =
        database.write("save marker") {
            dao.upsert(marker.toEntity())
            DONE
        }

    override suspend fun deleteGeofence(id: GeofenceId): AppResult<Unit> =
        database.write("delete zone") { dao.deleteGeofence(id.value).orNotFound("geofence") }

    override suspend fun deleteMarker(id: MarkerId): AppResult<Unit> =
        database.write("delete marker") { dao.deleteMarker(id.value).orNotFound("marker") }
}
