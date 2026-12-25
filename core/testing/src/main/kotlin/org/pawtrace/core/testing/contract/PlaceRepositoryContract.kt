package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker
import kotlin.test.assertEquals

private fun at(
    latE7: Int,
    lonE7: Int,
) = LatLonE7(Samples.PLACE.latE7 + latE7, Samples.PLACE.lonE7 + lonE7)

private val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, radiusM = 250.0))
private val meadow =
    Geofence(
        GeofenceId("meadow"),
        "Meadow",
        Geofence.Shape.Polygon(
            outer = listOf(at(0, 0), at(0, 90_001), at(80_003, 90_000), at(80_000, 7)),
            holes = listOf(listOf(at(20_000, 20_000), at(20_000, 30_000), at(30_000, 20_000))),
        ),
    )
private val car = UserMarker(MarkerId("car"), "Car", "car", Samples.PLACE)
private val hut = UserMarker(MarkerId("hut"), "Hut", "shelter", at(5, -5))

public val PlaceRepositoryContract: PortContract<PlaceRepository> =
    PortContract {
        case("zones come back as they were drawn, by name") { repository ->
            repository.saveGeofences(listOf(meadow, farm)).assertOk()
            assertEquals(listOf(farm, meadow), repository.geofences.first())
        }
        case("a zone can change") { repository ->
            repository.saveGeofences(listOf(farm)).assertOk()
            val changed = farm.copy(name = "House", shape = meadow.shape)
            repository.saveGeofences(listOf(changed)).assertOk()
            assertEquals(listOf(changed), repository.geofences.first())
        }
        case("a deleted zone is not there") { repository ->
            repository.saveGeofences(listOf(farm, meadow)).assertOk()
            repository.deleteGeofence(farm.id).assertOk()
            repository.deleteGeofence(farm.id).assertNotFound()
            assertEquals(listOf(meadow), repository.geofences.first())
        }
        case("a marker can move and be deleted") { repository ->
            repository.saveMarker(hut).assertOk()
            repository.saveMarker(car).assertOk()
            val moved = car.copy(position = at(400, 400))
            repository.saveMarker(moved).assertOk()
            assertEquals(listOf(moved, hut), repository.markers.first())
            repository.deleteMarker(car.id).assertOk()
            repository.deleteMarker(car.id).assertNotFound()
            assertEquals(listOf(hut), repository.markers.first())
        }
    }
