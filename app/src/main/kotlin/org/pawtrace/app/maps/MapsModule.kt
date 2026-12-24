package org.pawtrace.app.maps

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.pawtrace.app.BuildConfig
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.map.MapDownloadNotices
import org.pawtrace.core.domain.map.MapDownloadQueue
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapDownloads
import org.pawtrace.core.domain.map.MapLimits
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.map.MapUpdates
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.maps.OfflineMaps
import org.pawtrace.core.maps.download.MapDownloadWorker
import org.pawtrace.core.maps.download.WorkManagerDownloadQueue
import org.pawtrace.core.notifications.MapDownloadNotifications
import javax.inject.Provider
import javax.inject.Singleton

/** The maps are of the phone, so they are the same with the animals of the user and in a demo. */
@Module
@InstallIn(SingletonComponent::class)
object MapsModule {
    @Provides
    @Singleton
    fun maps(
        @ApplicationContext context: Context,
        settings: SettingsRepository,
        secrets: SecretStore,
        clock: Clock,
        dispatchers: DispatcherProvider,
    ): OfflineMaps {
        val userAgent = "${context.applicationInfo.loadLabel(context.packageManager)}/${BuildConfig.VERSION_NAME}"
        return OfflineMaps.open(context, userAgent, settings, secrets, clock, dispatchers.io)
    }

    @Provides
    fun sources(maps: OfflineMaps): MapSourceRegistry = maps.sources

    @Provides
    fun downloader(maps: OfflineMaps): MapDownloader = maps.downloader

    @Provides
    fun regions(storage: PawTraceStorage): MapRegionStore = storage.regions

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
    @Singleton
    fun queue(
        @ApplicationContext context: Context,
    ): MapDownloadQueue = WorkManagerDownloadQueue(context)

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
    fun notices(
        @ApplicationContext context: Context,
    ): MapDownloadNotices = MapDownloadNotifications(context)

    @Provides
    fun workers(
        download: Provider<RegionDownload>,
        notices: Provider<MapDownloadNotices>,
    ): MapDownloadWorker.Factory = MapDownloadWorker.Factory(download::get, notices::get)
}
