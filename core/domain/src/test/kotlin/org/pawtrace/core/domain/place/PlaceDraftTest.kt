package org.pawtrace.core.domain.place

import org.junit.jupiter.api.Test
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceDraftTest {
    private val id = GeofenceId("1")
    private val new = ZoneDraft(radiusM = 200)
    private val a = LatLonE7(426_315_000, 6_577_000)
    private val b = LatLonE7(426_315_000, 6_600_000)
    private val c = LatLonE7(426_400_000, 6_600_000)

    private fun ZoneDraft.save(old: Geofence? = null) = toGeofence(id, Samples.PLACE, "Zone 1", old)

    @Test
    fun `a circle is around the middle of the map`() {
        assertEquals(Geofence(id, "Zone 1", Geofence.Shape.Circle(Samples.PLACE, 200.0)), new.save())
        assertEquals("Farm", new.copy(name = " Farm ").save()?.name)
        assertEquals(ZoneProblem.WRONG_RADIUS, new.copy(radiusM = 0).problem)
        assertNull(new.copy(radiusM = 0).save())
    }

    @Test
    fun `a marker has the name that the user writes, or that of what it is`() {
        val car = UserMarker(MarkerId("1"), "Van", "car", a)
        assertEquals(car, MarkerDraft.of(car).toMarker(car.id, a, "Car"))
        val nameless = MarkerDraft(name = " ", iconKey = "car").toMarker(car.id, b, "Car")
        assertEquals(car.copy(name = "Car", position = b), nameless)
    }

    @Test
    fun `a polygon needs three different corners`() {
        val two =
            new
                .copy(kind = ZoneKind.POLYGON)
                .withCorner(a)
                .withCorner(a)
                .withCorner(b)
        assertEquals(listOf(a, b), two.corners)
        assertEquals(ZoneProblem.FEW_CORNERS, two.problem)
        assertEquals(ZoneProblem.FEW_CORNERS, two.withCorner(a).problem)
        assertNull(two.save())
        val three = two.withCorner(c)
        assertEquals(Geofence.Shape.Polygon(listOf(a, b, c)), three.save()?.shape)
        assertEquals(two, three.withoutLastCorner())
    }

    @Test
    fun `what is not drawn again stays, holes included`() {
        val hole = listOf(LatLonE7(426_320_000, 6_590_000), LatLonE7(426_320_000, 6_591_000), Samples.PLACE)
        val old = Geofence(id, "Farm", Geofence.Shape.Polygon(listOf(a, b, c), listOf(hole)))
        val draft = ZoneDraft.of(old, usualRadiusM = 200)
        assertEquals(old, draft.save(old))
        assertEquals(old.shape, draft.copy(name = "House").save(old)?.shape)
        val bigger = draft.withCorner(LatLonE7(426_400_000, 6_577_000))
        assertEquals(Geofence.Shape.Polygon(bigger.corners), bigger.save(old)?.shape)

        val circle = Geofence(id, "Pool", Geofence.Shape.Circle(Samples.PLACE, 35.0))
        assertEquals(circle, ZoneDraft.of(circle, usualRadiusM = 200).save(circle))
    }
}
