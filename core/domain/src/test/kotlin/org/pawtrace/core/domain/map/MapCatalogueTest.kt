package org.pawtrace.core.domain.map

import org.junit.jupiter.api.Test
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.TileFormat
import org.pawtrace.core.model.TileServer
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapCatalogueTest {
    /** The one that comes with the app and that the project publishes. */
    private val ours = File("../../catalog/map-sources.json").readText()

    @Test
    fun `the catalogue of the app`() {
        val sources = assertNotNull(MapCatalogue.parse(ours)).sources
        assertEquals(listOf("protomaps-basemap", "mapterhorn-terrain"), sources.map { it.id.value })
        assertEquals(listOf(MapSourceKind.VECTOR, MapSourceKind.ELEVATION), sources.map { it.kind })
        sources.forEach { source ->
            assertTrue(source.urls.size > 1, "${source.id} depends on one address")
            assertTrue(source.policy.offlineAllowed && !source.policy.requiresApiKey)
            assertEquals(setOf("en", "es"), source.names.keys)
            // Its policy forbids to download its tiles (SDD §12.4).
            assertTrue(source.urls.none { "tile.openstreetmap.org" in it })
        }
    }

    @Test
    fun `it is the same after writing it`() {
        val catalogue = assertNotNull(MapCatalogue.parse(ours))
        val tileServer =
            catalogue.sources.first().copy(
                strategy = DownloadStrategy.XYZ_TILES,
                urls = listOf("https://example.org/{z}/{x}/{y}.jpg"),
                date = null,
                tiles = TileServer(TileFormat.JPEG, mapOf(0 to 10_000L, 14 to 25_000L)),
            )
        listOf(catalogue, catalogue.copy(revision = 9, sources = listOf(tileServer))).forEach {
            assertEquals(it, MapCatalogue.parse(it.toJson()))
        }
    }

    @Test
    fun `a field that this version does not know is not a problem`() {
        assertNotNull(MapCatalogue.parse(ours.replaceFirst(""""revision"""", """"new": [1], "revision"""")))
    }

    @Test
    fun `what is not valid`() {
        mapOf(
            "empty" to "",
            "a page" to "<html>Welcome</html>",
            "another kind of JSON" to "[]",
            "half a file" to ours.take(ours.length / 2),
            "a later schema" to ours.replaceFirst(""""schemaVersion": 1""", """"schemaVersion": 2"""),
            "a source without policy" to ours.replaceFirst(""""policy"""", """"other""""),
            "an unknown strategy" to ours.replaceFirst("PMTILES_EXTRACT", "MAGIC"),
            "without HTTPS" to ours.replaceFirst("https://build", "http://build"),
            "an impossible zoom" to ours.replaceFirst(""""maxZoomOffline": 15""", """"maxZoomOffline": 99"""),
            "a wrong date" to ours.replaceFirst("yyyyMMdd", "{"),
            "the same source twice" to ours.replaceFirst("mapterhorn-terrain", "protomaps-basemap"),
        ).forEach { (name, text) ->
            assertTrue(text != ours, name)
            assertNull(MapCatalogue.parse(text), name)
        }
    }
}
