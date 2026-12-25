package org.pawtrace.core.domain.place

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.alert.withEnabled
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import kotlin.test.assertEquals

class PlaceKeeperTest {
    private val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, 200.0))
    private val car = UserMarker(MarkerId("car"), "Car", "car", Samples.PLACE)
    private val hut = UserMarker(MarkerId("hut"), "Hut", "shelter", Samples.PLACE)
    private val places = InMemoryPlaceRepository(listOf(farm), listOf(car, hut))
    private val alerts = InMemoryAlertRepository()
    private val storage = InMemoryTextFiles()
    private val files = storage.files
    private val keeper = PlaceKeeper(places, alerts, storage)

    private fun common(id: String) = RuleCommon(RuleId(id), Severity.WARNING)

    @Test
    fun `an alert keeps its places, also while it is off`() =
        runTest {
            val fence = AlertRule.GeofenceCrossing(common("1"), farm.id, GeofenceTrigger.EXIT)
            alerts.saveRule(fence.withEnabled(false))
            alerts.saveRule(AlertRule.LeashDistance(common("2"), reference = LeashReference.Marker(car.id)))
            alerts.saveRule(AlertRule.LeashDistance(common("3"), fallback = hut.id))
            assertEquals(UsedPlaces(setOf(farm.id), setOf(car.id, hut.id)), keeper.used.first())
            val inUse = AppResult.Err(AppError.InUse("place"))
            assertEquals(inUse, keeper.delete(farm.id))
            assertEquals(inUse, keeper.delete(car.id))
            assertEquals(inUse, keeper.delete(hut.id))

            listOf("1", "2").forEach { alerts.deleteRule(RuleId(it)) }
            assertEquals(AppResult.Ok(Unit), keeper.delete(farm.id))
            assertEquals(AppResult.Ok(Unit), keeper.delete(car.id))
            assertEquals(emptyList(), places.geofences.first())
            assertEquals(listOf(hut), places.markers.first())
        }

    @Test
    fun `the zones of a file join the others, and each one has its own name`() =
        runTest {
            val ring = "[[[0,0],[1,0],[1,1],[0,0]]]"
            files["parts"] =
                """{"type":"Feature","properties":{"name":"Meadow"},
                "geometry":{"type":"MultiPolygon","coordinates":[$ring,$ring]}}"""
            files["one"] = """{"type":"Polygon","coordinates":$ring}"""
            assertEquals(AppResult.Ok(2), keeper.import("parts", "Zone"))
            assertEquals(AppResult.Ok(1), keeper.import("one", "Zone"))
            assertEquals(listOf("Farm", "Meadow 1", "Meadow 2", "Zone"), places.geofences.first().map { it.name })
        }

    @Test
    fun `a file that is wrong changes nothing`() =
        runTest {
            files["text"] = "hello"
            assertEquals(AppResult.Err(AppError.ZoneFileUnreadable), keeper.import("text", "Zone"))
            assertEquals(AppResult.Err(AppError.NotFound("file")), keeper.import("gone", "Zone"))
            assertEquals(listOf(farm), places.geofences.first())
        }

    @Test
    fun `the zones that go to a file come back in another phone`() =
        runTest {
            assertEquals(AppResult.Ok(Unit), keeper.export("mine"))
            places.deleteGeofence(farm.id)
            assertEquals(AppResult.Ok(1), keeper.import("mine", "Zone"))
            assertEquals(listOf(farm.name to farm.shape), places.geofences.first().map { it.name to it.shape })
        }
}
