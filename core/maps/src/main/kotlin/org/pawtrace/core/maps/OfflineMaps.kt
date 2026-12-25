package org.pawtrace.core.maps

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.file.BinaryFiles
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapFileImporter
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.maps.catalogue.CatalogueMapSourceRegistry
import org.pawtrace.core.maps.catalogue.SourceAddresses
import org.pawtrace.core.maps.download.MapFolder
import org.pawtrace.core.maps.download.SourceMapDownloader
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.maps.importing.ContentBinaryFiles
import org.pawtrace.core.maps.importing.ContentFiles
import org.pawtrace.core.maps.importing.ContentMapImporter
import org.pawtrace.core.maps.importing.ContentTextFiles

/** The ports that this module implements for the maps of the phone. */
class OfflineMaps private constructor(
    val sources: MapSourceRegistry,
    val downloader: MapDownloader,
    val importer: MapFileImporter,
    /** The zones that the user draws in a computer come in files too. */
    val texts: TextFiles,
    val binaries: BinaryFiles,
) {
    companion object {
        /** The file of `catalog/` that comes with the app. */
        private const val CATALOGUE = "map-sources.json"

        /**
         * Call it once per process.
         *
         * @param userAgent identifies the app in the servers of the maps, as many of them require.
         */
        fun open(
            context: Context,
            userAgent: String,
            settings: SettingsRepository,
            secrets: SecretStore,
            clock: Clock,
            io: CoroutineDispatcher,
        ): OfflineMaps {
            val dispatcher = Dispatcher().apply { maxRequestsPerHost = Defaults.MAPS_DOWNLOAD_CONCURRENCY.range.last }
            val server = MapServer(OkHttpClient.Builder().dispatcher(dispatcher).build(), userAgent)
            val files = MapFolder(context.filesDir.resolve("maps"), io)
            val picked = ContentFiles(context, io)
            return OfflineMaps(
                CatalogueMapSourceRegistry(
                    bundled = {
                        context.assets
                            .open(CATALOGUE)
                            .bufferedReader()
                            .use { it.readText() }
                    },
                    folder = context.filesDir.resolve("map-sources"),
                    settings,
                    server,
                    io,
                ),
                SourceMapDownloader(
                    files,
                    server,
                    SourceAddresses(secrets, clock),
                    settings,
                    io,
                ),
                ContentMapImporter(context, files, io),
                ContentTextFiles(picked),
                ContentBinaryFiles(picked),
            )
        }
    }
}
