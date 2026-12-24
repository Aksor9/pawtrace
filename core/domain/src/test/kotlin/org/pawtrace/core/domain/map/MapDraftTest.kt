package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapDraftTest {
    private val base = source.copy(kind = MapSourceKind.VECTOR, policy = source.policy.copy(maxZoomOffline = 15))
    private val paid = base.copy(id = MapSourceId("paid"), policy = base.policy.copy(requiresApiKey = true))
    private val forbidden = base.copy(id = MapSourceId("no"), policy = base.policy.copy(offlineAllowed = false))
    private val relief =
        base.copy(
            id = MapSourceId("relief"),
            kind = MapSourceKind.ELEVATION,
            policy = base.policy.copy(maxZoomOffline = 12),
        )
    private val all = listOf(relief, forbidden, paid, base)
    private val draft = MapDraft(ordesa.bounds, "Ordesa")

    @Test
    fun `it proposes a base map that needs nothing, until the user chooses`() {
        assertEquals(listOf(base), draft.chosenFrom(all))
        assertEquals(emptyList(), draft.chosenFrom(listOf(relief, forbidden, paid)))
        val both = draft.toggle(relief.id, all)
        assertEquals(listOf(relief, base), both.chosenFrom(all))
        val none = both.toggle(base.id, all).toggle(relief.id, all)
        assertEquals(emptyList(), none.chosenFrom(all))
    }

    @Test
    fun `the detail is what the user wants, if some source has it`() =
        runTest {
            val settings = InMemorySettingsRepository().settings.first()
            assertEquals(3..15, draft.zoomsFrom(all))
            assertEquals(settings[Defaults.MAPS_DEFAULT_MAX_ZOOM], draft.zoomFrom(all, settings))
            assertEquals(9, draft.withZoom(9).zoomFrom(all, settings))
            val onlyRelief = draft.toggle(base.id, all).toggle(relief.id, all)
            assertEquals(3..12, onlyRelief.zoomsFrom(all))
            assertEquals(12, onlyRelief.withZoom(15).zoomFrom(all, settings))
        }

    @Test
    fun `it survives the death of the app`() {
        val changed = draft.toggle(relief.id, all).withZoom(11)
        assertEquals(changed, Json.decodeFromString(Json.encodeToString(changed)))
        assertEquals(ordesa.bounds, changed.area)
    }

    @Test
    fun `a map of the world is told apart from that of a country`() {
        assertTrue(BoundingBox.WORLD.isWorld)
        assertFalse(ordesa.bounds.isWorld)
        assertFalse(BoundingBox(LatLonE7.ofDegrees(-18.0, 177.0), LatLonE7.ofDegrees(-16.0, -179.0)).isWorld)
    }
}
