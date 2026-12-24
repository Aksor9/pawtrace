package org.pawtrace.core.domain.map

import org.pawtrace.core.domain.map.MapSourceDraft.Problem
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.TileFormat
import org.pawtrace.core.model.TileServer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MapSourceDraftTest {
    private val id = MapSourceId("own")
    private val server =
        MapSourceDraft(
            name = " My mountains ",
            address = " https://tiles.example.org/{z}/{x}/{y}.jpg?key={key} ",
            attribution = " Some mapper ",
            maxZoom = 16,
            areTermsAccepted = true,
        )

    private val empty = MapSourceDraft(maxZoom = 15)

    @Test
    fun `a tile server`() {
        val source = assertNotNull(server.toSource(id, 25_000))
        assertEquals(mapOf("en" to "My mountains"), source.names)
        assertEquals("Some mapper", source.attribution)
        assertEquals(DownloadStrategy.XYZ_TILES to MapSourceKind.RASTER, source.strategy to source.kind)
        assertEquals(listOf("https://tiles.example.org/{z}/{x}/{y}.jpg?key={key}"), source.urls)
        assertEquals(TileServer(TileFormat.JPEG, mapOf(0 to 25_000L)), source.tiles)
        assertEquals(true to 16, source.policy.requiresApiKey to source.policy.maxZoomOffline)
        assertNull(source.styleFamily)
    }

    @Test
    fun `a file of PMTiles`() {
        val file = server.copy(address = "https://example.org/world.pmtiles")
        val source = assertNotNull(file.toSource(id, 25_000))
        assertEquals(DownloadStrategy.PMTILES_EXTRACT to null, source.strategy to source.tiles)
        assertEquals(MapSourceKind.VECTOR to MapLook.PROTOMAPS_V4, source.kind to source.styleFamily)
        assertFalse(source.policy.requiresApiKey)
        val relief = assertNotNull(file.copy(chosenKind = MapSourceKind.ELEVATION).toSource(id, 25_000))
        assertEquals(MapSourceKind.ELEVATION to null, relief.kind to relief.styleFamily)
    }

    @Test
    fun `the images of a server can not be drawn as lines`() {
        assertEquals(listOf(MapSourceKind.RASTER, MapSourceKind.ELEVATION), server.kinds)
        assertEquals(MapSourceKind.RASTER, server.copy(chosenKind = MapSourceKind.VECTOR).kind)
        assertEquals(MapSourceKind.ELEVATION, server.copy(chosenKind = MapSourceKind.ELEVATION).kind)
    }

    @Test
    fun `the user can correct what the address says of the images`() {
        assertEquals(TileFormat.PNG, server.copy(address = "https://example.org/{z}/{x}/{y}").format)
        assertEquals(TileFormat.WEBP, server.copy(address = "https://example.org/webp/{z}/{x}/{y}").format)
        assertEquals(TileFormat.PNG, server.copy(chosenFormat = TileFormat.PNG).format)
    }

    @Test
    fun `it says all that is missing`() {
        assertEquals(Problem.entries.toSet(), empty.problems)
        assertNull(empty.toSource(id, 25_000))
        listOf(
            "http://example.org/map.pmtiles",
            "example.org/map.pmtiles",
            "https://example.org",
            "https://localhost/map.pmtiles",
            "https://example.org/a map.pmtiles",
            "https://example.org/{z}/{x}.png",
        ).forEach { assertEquals(setOf(Problem.WRONG_ADDRESS), server.copy(address = it).problems, it) }
    }
}
