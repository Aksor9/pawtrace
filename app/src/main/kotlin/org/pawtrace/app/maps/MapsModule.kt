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
import org.pawtrace.core.domain.file.BinaryFiles
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.map.MapDownloadNotices
import org.pawtrace.core.domain.map.MapDownloadQueue
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.maps.OfflineMaps
import org.pawtrace.core.maps.download.MapDownloadWorker
import org.pawtrace.core.maps.download.WorkManagerDownloadQueue
import org.pawtrace.core.maps.terrain.DownloadedTerrain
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

    /** Any file that the user picks, not only those of a map. */
    @Provides
    fun textFiles(maps: OfflineMaps): TextFiles = maps.texts

    @Provides
    fun binaryFiles(maps: OfflineMaps): BinaryFiles = maps.binaries

    @Provides
    fun regions(storage: PawTraceStorage): MapRegionStore = storage.regions

    /** With its tiles in memory, so there is only one. */
    @Provides
    @Singleton
    fun terrain(
        regions: MapRegionStore,
        dispatchers: DispatcherProvider,
    ): Terrain = DownloadedTerrain(regions, dispatchers.io)

    @Provides
    @Singleton
    fun queue(
        @ApplicationContext context: Context,
    ): MapDownloadQueue = WorkManagerDownloadQueue(context)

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
