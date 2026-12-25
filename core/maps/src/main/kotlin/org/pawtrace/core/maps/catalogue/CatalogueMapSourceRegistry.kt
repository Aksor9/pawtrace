package org.pawtrace.core.maps.catalogue

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.map.MapCatalogue
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The catalogue that comes with the app, or a newer one from `maps.catalogUrl`, and the sources of the user.
 *
 * @param bundled the text of the catalogue of the app.
 * @param folder where the app keeps the other two.
 */
class CatalogueMapSourceRegistry(
    private val bundled: () -> String,
    private val folder: File,
    private val settings: SettingsRepository,
    private val server: MapServer,
    private val io: CoroutineDispatcher,
) : MapSourceRegistry {
    private class Lists(
        val catalogue: MapCatalogue,
        val own: MapCatalogue,
    ) {
        /** A new catalogue can bring a source that the user already had. */
        val all: List<MapSource> = catalogue.sources + own.sources.filterNot { it.id in catalogue }
    }

    private val lists = MutableStateFlow<Lists?>(null)
    private val changes = Mutex()

    private val known = lists.onStart { changes.withLock { loaded() } }.filterNotNull()

    override val sources: Flow<List<MapSource>> = known.map { it.all }

    override val own: Flow<Set<MapSourceId>> =
        known.map { now ->
            now.own.sources
                .map { it.id }
                .filterNot { it in now.catalogue }
                .toSet()
        }

    override suspend fun add(
        source: MapSource,
        areTermsAccepted: Boolean,
    ): AppResult<Unit> =
        changes.withLock {
            val now = loaded()
            when {
                !areTermsAccepted -> AppResult.Err(AppError.InvalidInput("terms"))
                now.all.any { it.id == source.id } -> AppResult.Err(AppError.InvalidInput("id"))
                else -> saveOwn(now, now.own.sources + source)
            }
        }

    override suspend fun remove(id: MapSourceId): AppResult<Unit> =
        changes.withLock {
            val now = loaded()
            if (id in now.own) {
                saveOwn(now, now.own.sources.filterNot { it.id == id })
            } else {
                AppResult.Err(AppError.NotFound("map source"))
            }
        }

    override suspend fun refresh(): AppResult<Unit> {
        val url = settings.settings.first()[Defaults.MAPS_CATALOG_URL].toHttpUrlOrNull()
        val request = url?.let { Request.Builder().url(it).build() }
        return if (request == null) AppResult.Err(AppError.InvalidInput("url")) else download(request)
    }

    private suspend fun download(request: Request): AppResult<Unit> =
        server
            .get(request) { response ->
                val content = response.body.source()
                val text = if (content.request(MAX_BYTES + 1)) null else content.readUtf8()
                val catalogue = text?.let(MapCatalogue::parse)
                if (catalogue == null) AppResult.Err(AppError.MapCatalogueInvalid) else AppResult.Ok(catalogue)
            }.flatMap { new ->
                changes.withLock {
                    val now = loaded()
                    if (new.revision <= now.catalogue.revision) {
                        AppResult.Ok(Unit)
                    } else {
                        write(CATALOGUE, new).map { lists.value = Lists(new, now.own) }
                    }
                }
            }

    /** Only inside [changes]. */
    private suspend fun loaded(): Lists =
        lists.value ?: withContext(io) {
            val ours = checkNotNull(MapCatalogue.parse(bundled())) { "The catalogue of the app is not valid" }
            // After an update, the one of the app can be the newest.
            val catalogue = read(CATALOGUE)?.takeIf { it.revision > ours.revision } ?: ours
            Lists(catalogue, read(OWN) ?: MapCatalogue(0, emptyList()))
        }.also { lists.value = it }

    private suspend fun saveOwn(
        now: Lists,
        sources: List<MapSource>,
    ): AppResult<Unit> {
        val own = MapCatalogue(now.own.revision + 1, sources)
        return write(OWN, own).map { lists.value = Lists(now.catalogue, own) }
    }

    private fun read(name: String): MapCatalogue? =
        try {
            MapCatalogue.parse(File(folder, name).readText())
        } catch (_: IOException) {
            null
        }

    /** Beside the final file first, so that a cut never leaves half a file. */
    private suspend fun write(
        name: String,
        catalogue: MapCatalogue,
    ): AppResult<Unit> =
        withContext(io) {
            try {
                folder.mkdirs()
                val new = File(folder, "$name.new").apply { writeText(catalogue.toJson()) }
                Files.move(new.toPath(), File(folder, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
                AppResult.Ok(Unit)
            } catch (_: IOException) {
                AppResult.Err(AppError.Storage("save map sources"))
            }
        }

    private companion object {
        const val CATALOGUE = "catalogue.json"
        const val OWN = "own-sources.json"

        /** The real one has a few KB. */
        const val MAX_BYTES = 1L shl 20
    }
}
