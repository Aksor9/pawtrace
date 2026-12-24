package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker

public class InMemoryPlaceRepository(
    geofences: List<Geofence> = emptyList(),
    markers: List<UserMarker> = emptyList(),
) : PlaceRepository {
    private val geofencesById = MutableStateFlow(geofences.associateBy { it.id })
    private val markersById = MutableStateFlow(markers.associateBy { it.id })

    override val geofences: Flow<List<Geofence>> = geofencesById.map { all -> all.values.sortedBy { it.name } }

    override val markers: Flow<List<UserMarker>> = markersById.map { all -> all.values.sortedBy { it.name } }

    override suspend fun saveGeofences(geofences: List<Geofence>): AppResult<Unit> {
        geofencesById.update { all -> all + geofences.associateBy { it.id } }
        return DONE
    }

    override suspend fun saveMarker(marker: UserMarker): AppResult<Unit> = markersById.put(marker.id, marker)

    override suspend fun deleteGeofence(id: GeofenceId): AppResult<Unit> = geofencesById.delete(id, "geofence")

    override suspend fun deleteMarker(id: MarkerId): AppResult<Unit> = markersById.delete(id, "marker")
}
