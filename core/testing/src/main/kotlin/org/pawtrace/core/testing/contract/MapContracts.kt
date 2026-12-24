package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val ordesa =
    OfflineRegion(
        id = RegionId("1"),
        sourceId = MapSourceId("basemap"),
        look = MapLook(MapSourceKind.VECTOR, "© OpenStreetMap"),
        name = "Ordesa",
        bounds = BoundingBox(LatLonE7.ofDegrees(42.5, -0.2), LatLonE7.ofDegrees(42.8, 0.2)),
        minZoom = 0,
        maxZoom = 14,
        status = RegionStatus.QUEUED,
    )
private val aneto = ordesa.copy(id = RegionId("2"), name = "Aneto")

public val MapRegionStoreContract: PortContract<MapRegionStore> =
    PortContract {
        case("regions are saved, replaced and deleted") { store ->
            store.save(ordesa).assertOk()
            store.save(aneto).assertOk()
            assertEquals(listOf(aneto, ordesa), store.regions.first())
            val downloading = ordesa.copy(status = RegionStatus.DOWNLOADING, sizeBytes = 1_000)
            store.save(downloading).assertOk()
            assertEquals(listOf(aneto, downloading), store.regions.first())
            store.delete(aneto.id).assertOk()
            assertEquals(listOf(downloading), store.regions.first())
            store.delete(aneto.id).assertNotFound()
        }
        case("a region keeps where its map comes from and what stopped it") { store ->
            val outdated =
                ordesa.copy(
                    status = RegionStatus.FATAL_ERROR,
                    filePath = "/maps/ordesa",
                    version = "2026-03-02",
                    downloadedAt = Samples.START,
                    errorCode = "MAP-010",
                )
            store.save(outdated).assertOk()
            assertEquals(listOf(outdated), store.regions.first())
        }
        case("a change starts from the region as it is") { store ->
            store.save(ordesa).assertOk()
            val renamed = ordesa.copy(name = "Pineta")
            assertEquals(AppResult.Ok(renamed), store.update(ordesa.id) { it.copy(name = "Pineta") })
            assertEquals(
                AppResult.Ok(null),
                store.update(ordesa.id) {
                    assertEquals(renamed, it)
                    null
                },
            )
            assertEquals(listOf(renamed), store.regions.first())
            store.update(aneto.id) { it }.assertNotFound()
        }
    }

private val own =
    MapSource(
        id = MapSourceId("contract-own-source"),
        names = mapOf("en" to "Mine", "es" to "Mía"),
        kind = MapSourceKind.RASTER,
        strategy = DownloadStrategy.FILE_IMPORT,
        urls = emptyList(),
        attribution = "Me",
        license = "CC0-1.0",
        policy = MapSourcePolicy(true, 16, 1_000_000, requiresApiKey = false, termsUrl = "https://example.org"),
    )

/** The implementation must come with a catalogue of at least one source. */
public val MapSourceRegistryContract: PortContract<MapSourceRegistry> =
    PortContract {
        case("the sources of the user join the catalogue") { registry ->
            val catalogue = registry.sources.first()
            registry.add(own, areTermsAccepted = true).assertOk()
            assertEquals(catalogue.toSet() + own, registry.sources.first().toSet())
            assertEquals(setOf(own.id), registry.own.first())
            registry.remove(own.id).assertOk()
            assertEquals(emptySet(), registry.own.first())
            assertEquals(catalogue, registry.sources.first())
        }
        case("an identifier is used once") { registry ->
            val taken = registry.sources.first().first()
            registry.add(own.copy(id = taken.id), areTermsAccepted = true).assertFails(AppError.InvalidInput("id"))
            registry.add(own, areTermsAccepted = true).assertOk()
            registry.add(own, areTermsAccepted = true).assertFails(AppError.InvalidInput("id"))
        }
        case("the user has to accept the terms") { registry ->
            registry.add(own, areTermsAccepted = false).assertFails(AppError.InvalidInput("terms"))
            assertTrue(own !in registry.sources.first())
        }
        case("the catalogue can not be removed by hand") { registry ->
            val catalogued = registry.sources.first().first()
            registry.remove(catalogued.id).assertNotFound()
            assertTrue(catalogued in registry.sources.first())
        }
        case("a refresh keeps the sources of the user") { registry ->
            registry.add(own, areTermsAccepted = true).assertOk()
            registry.refresh().assertOk()
            assertTrue(own in registry.sources.first())
        }
    }
