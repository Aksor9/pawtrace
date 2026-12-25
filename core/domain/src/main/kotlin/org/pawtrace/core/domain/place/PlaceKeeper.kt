package org.pawtrace.core.domain.place

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker
import kotlin.uuid.Uuid

/** What the user does with the zones and the markers. An alert never loses the place that it looks at. */
public class PlaceKeeper(
    private val places: PlaceRepository,
    private val alerts: AlertRepository,
    private val files: TextFiles,
) {
    /** The zones and markers that some alert needs, also if it is turned off. */
    public val used: Flow<UsedPlaces> =
        alerts.rules.map { rules ->
            UsedPlaces(rules.mapNotNull { it.geofence }.toSet(), rules.flatMap { it.markers }.toSet())
        }

    public suspend fun save(geofence: Geofence): AppResult<Unit> = places.saveGeofences(listOf(geofence))

    public suspend fun save(marker: UserMarker): AppResult<Unit> = places.saveMarker(marker)

    /** Fails with [AppError.InUse] if an alert needs it. */
    public suspend fun delete(id: GeofenceId): AppResult<Unit> =
        if (id in used.first().geofences) IN_USE else places.deleteGeofence(id)

    /** As the other [delete]. */
    public suspend fun delete(id: MarkerId): AppResult<Unit> =
        if (id in used.first().markers) IN_USE else places.deleteMarker(id)

    /**
     * Adds the zones of a GeoJSON file. Those that already are there stay.
     *
     * @param nameless what to call those without a name.
     * @return how many there were.
     */
    public suspend fun import(
        address: String,
        nameless: String,
    ): AppResult<Int> =
        files.read(address).flatMap(ZoneFile::read).flatMap { zones ->
            places.saveGeofences(zones.named(nameless)).map { zones.size }
        }

    /** Takes the zones and the markers to a file that other programs open (RF-MAP-11). */
    public suspend fun export(address: String): AppResult<Unit> {
        val zones = places.geofences.first()
        val markers = places.markers.first()
        return files.write(address, ZoneFile.write(zones, markers))
    }

    /** Several zones with the same name could not be told apart in an alert, so they have a number. */
    private fun List<ZoneInFile>.named(nameless: String): List<Geofence> {
        val names = map { it.name ?: nameless }
        val repeated = names.groupingBy { it }.eachCount().filterValues { it > 1 }
        return mapIndexed { index, zone ->
            val name = names[index]
            val number = names.take(index + 1).count { it == name }
            val id = GeofenceId(Uuid.random().toString())
            Geofence(id, if (name in repeated) "$name $number" else name, zone.shape)
        }
    }

    private companion object {
        val IN_USE = AppResult.Err(AppError.InUse("place"))
    }
}

public data class UsedPlaces(
    public val geofences: Set<GeofenceId> = emptySet(),
    public val markers: Set<MarkerId> = emptySet(),
)

private val AlertRule.geofence: GeofenceId?
    get() = (this as? AlertRule.GeofenceCrossing)?.geofenceId

private val AlertRule.markers: List<MarkerId>
    get() =
        when (this) {
            is AlertRule.LeashDistance -> listOfNotNull((reference as? LeashReference.Marker)?.id, fallback)
            else -> emptyList()
        }
