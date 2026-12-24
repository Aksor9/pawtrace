package org.pawtrace.app.maps

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import org.pawtrace.app.AppScope
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.map.MapDownloadQueue
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapDownloads
import org.pawtrace.core.domain.map.MapImports
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.map.MapLimits
import org.pawtrace.core.domain.map.MapPlanner
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.map.MapUpdates
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.maps.OfflineMaps
import javax.inject.Singleton

/** What the app does with the maps that [MapsModule] brings. */
@Module
@InstallIn(SingletonComponent::class)
object MapUseCasesModule {
    @Provides
    fun limits(
        settings: SettingsRepository,
        downloader: MapDownloader,
    ): MapLimits = MapLimits(settings, downloader)

    @Provides
    @Singleton
    fun download(
        regions: MapRegionStore,
        sources: MapSourceRegistry,
        limits: MapLimits,
        downloader: MapDownloader,
        clock: Clock,
    ): RegionDownload = RegionDownload(regions, sources, limits, downloader, clock)

    @Provides
    fun downloads(
        regions: MapRegionStore,
        queue: MapDownloadQueue,
        downloader: MapDownloader,
        download: RegionDownload,
    ): MapDownloads = MapDownloads(regions, queue, downloader, download)

    @Provides
    fun updates(
        regions: MapRegionStore,
        sources: MapSourceRegistry,
        downloader: MapDownloader,
        settings: SettingsRepository,
        clock: Clock,
    ): MapUpdates = MapUpdates(regions, sources, downloader, settings, clock)

    @Provides
    fun planner(
        limits: MapLimits,
        downloader: MapDownloader,
    ): MapPlanner = MapPlanner(limits, downloader)

    @Provides
    fun keys(secrets: SecretStore): MapKeys = MapKeys(secrets)

    @Provides
    @Singleton
    fun imports(
        regions: MapRegionStore,
        maps: OfflineMaps,
        limits: MapLimits,
        clock: Clock,
        @AppScope scope: CoroutineScope,
    ): MapImports = MapImports(regions, maps.importer, limits, clock, scope)
}
