package org.pawtrace.feature.offlinemaps

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.ImportedMap
import org.pawtrace.core.domain.map.InstalledMap
import org.pawtrace.core.domain.map.MapDownloads
import org.pawtrace.core.domain.map.MapImports
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.map.MapLimits
import org.pawtrace.core.domain.map.MapPlanner
import org.pawtrace.core.domain.map.MapSizes
import org.pawtrace.core.domain.map.MapUpdates
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMapDownloadQueue
import org.pawtrace.core.testing.fake.FakeMapDownloader
import org.pawtrace.core.testing.fake.FakeMapFileImporter
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.feature.offlinemaps.download.DownloadMapInputs
import org.pawtrace.feature.offlinemaps.download.DownloadMapViewModel
import org.pawtrace.feature.offlinemaps.download.SourceOffer
import org.pawtrace.feature.offlinemaps.list.MapShelf
import org.pawtrace.feature.offlinemaps.list.OfflineMapsViewModel
import org.pawtrace.feature.offlinemaps.source.AddSourceViewModel

/** The maps of a phone, without files nor network. */
internal class MapWorld(
    val registry: InMemoryMapSourceRegistry = InMemoryMapSourceRegistry(listOf(Maps.base, Maps.relief)),
) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val clock = FakeClock()
    val regions = InMemoryMapRegionStore()
    val downloader = FakeMapDownloader()
    val queue = FakeMapDownloadQueue()
    val importer = FakeMapFileImporter()
    val settings = InMemorySettingsRepository()
    val secrets = InMemorySecretStore()
    val keys = MapKeys(secrets)
    val phone = FakeLocationSource()
    private val limits = MapLimits(settings, downloader)
    val download = RegionDownload(regions, registry, limits, downloader, clock)
    private val downloads = MapDownloads(regions, queue, downloader, download)

    fun fill(vararg maps: OfflineRegion) = runBlocking { maps.forEach { regions.save(it) } }

    fun stored(): List<OfflineRegion> = runBlocking { regions.regions.first() }

    /** Each level of detail takes the double, as almost in reality. */
    fun sizesFrom(bytesAtZero: Long) {
        downloader.estimate = { query ->
            val all = (0..query.maxZoom).associateWith { bytesAtZero shl it }
            AppResult.Ok(MapSizes(all.filterValues { it <= query.maxBytes }, isExact = true))
        }
    }

    fun list() =
        OfflineMapsViewModel(
            MapShelf(regions, download, downloader, settings),
            downloads,
            MapImports(regions, importer, limits, clock, CoroutineScope(Dispatchers.Main)),
            registry,
            MapUpdates(regions, registry, downloader, settings, clock),
        )

    fun choice(saved: SavedStateHandle = SavedStateHandle()): DownloadMapViewModel {
        val users =
            UserLocator(phone, FakeMeshGateway(), InMemoryPositionRepository(), FakeBatterySaver(), settings, clock)
        val offer = SourceOffer(registry, keys)
        val inputs = DownloadMapInputs(regions, download, users, settings, offer)
        return DownloadMapViewModel(inputs, offer, MapPlanner(limits, downloader), downloads, saved)
    }

    fun newSource(saved: SavedStateHandle = SavedStateHandle()) = AddSourceViewModel(registry, settings, saved)
}

internal object Maps {
    val base =
        MapSource(
            id = MapSourceId("basemap"),
            names = mapOf("en" to "OpenStreetMap", "es" to "OpenStreetMap"),
            kind = MapSourceKind.VECTOR,
            strategy = DownloadStrategy.PMTILES_EXTRACT,
            urls = listOf("https://example.org/map.pmtiles"),
            attribution = "© OpenStreetMap contributors",
            license = "ODbL-1.0",
            policy = MapSourcePolicy(true, 15, 2_000_000_000, requiresApiKey = false, termsUrl = "https://example.org"),
        )
    val relief =
        base.copy(
            id = MapSourceId("relief"),
            names = mapOf("en" to "Mountain relief", "es" to "Relieve de las montañas"),
            kind = MapSourceKind.ELEVATION,
            attribution = "© Mapterhorn",
            license = "",
            policy = base.policy.copy(maxZoomOffline = 12),
        )
    val paid =
        base.copy(
            id = MapSourceId("paid"),
            names = mapOf("en" to "Hiking maps", "es" to "Mapas de senderismo"),
            kind = MapSourceKind.RASTER,
            attribution = "© Hiking maps",
            license = "",
            policy = base.policy.copy(requiresApiKey = true),
        )
    val ordesa =
        OfflineRegion(
            id = RegionId("ordesa"),
            sourceId = base.id,
            look = base.look,
            name = "Ordesa",
            bounds = BoundingBox(LatLonE7.ofDegrees(42.5, -0.2), LatLonE7.ofDegrees(42.8, 0.2)),
            minZoom = 0,
            maxZoom = 14,
            status = RegionStatus.COMPLETED,
            filePath = "/maps/ordesa.pmtiles",
            sizeBytes = 48_000_000,
            version = "v1",
        )
    val imported =
        ordesa.copy(
            id = RegionId("imported"),
            sourceId = MapSourceId.FILE,
            look = paid.look,
            name = "Aneto 1:25.000",
            sizeBytes = 210_000_000,
            version = null,
        )

    /** What a file with [imported] says about itself. */
    val file =
        with(imported) {
            ImportedMap(name, look, bounds, minZoom..maxZoom, InstalledMap("/maps/imported.pmtiles", sizeBytes, null))
        }
}
