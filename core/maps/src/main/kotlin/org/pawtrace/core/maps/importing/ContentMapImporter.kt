package org.pawtrace.core.maps.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Html
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.ImportedMap
import org.pawtrace.core.domain.map.InstalledMap
import org.pawtrace.core.domain.map.MapFileImporter
import org.pawtrace.core.domain.map.MapFileRequest
import org.pawtrace.core.maps.download.MapFolder
import org.pawtrace.core.maps.pmtiles.FileByteSource
import org.pawtrace.core.maps.pmtiles.PmtilesHeader
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.maps.pmtiles.decoding
import org.pawtrace.core.maps.pmtiles.storing
import org.pawtrace.core.model.MapLook
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

/** Copies the files that the user picks, which can also be in another app or in a cloud. */
internal class ContentMapImporter(
    private val context: Context,
    private val files: MapFolder,
    private val io: CoroutineDispatcher,
) : MapFileImporter {
    override suspend fun import(
        request: MapFileRequest,
        onProgress: (DownloadProgress?) -> Unit,
        keep: suspend (ImportedMap) -> AppResult<Unit>,
    ): AppResult<Unit> =
        files.keeping(request.id) {
            var isKept = false
            try {
                val origin = withContext(io) { Origin.of(context, Uri.parse(request.address)) }
                val target = files.target(request.id)
                copy(origin, target, request.maxBytes, onProgress)
                    .flatMap { read(target, origin.name) }
                    .flatMap { describe ->
                        files.install(request.id, target).flatMap { file ->
                            keep(describe(InstalledMap(file.path, file.length(), version = null)))
                        }
                    }.also { isKept = it is AppResult.Ok }
            } finally {
                if (!isKept) withContext(NonCancellable) { files.discard(request.id, kept = null) }
            }
        }

    private class Origin(
        val uri: Uri,
        val name: String?,
        val size: Long?,
    ) {
        companion object {
            /** Some apps say neither the name nor the size of what they give. */
            fun of(
                context: Context,
                uri: Uri,
            ): Origin {
                val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
                return context.contentResolver.query(uri, columns, null, null, null)?.use { row ->
                    if (row.moveToFirst()) {
                        val name = row.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val size = row.getColumnIndex(OpenableColumns.SIZE)
                        Origin(
                            uri,
                            name = if (name < 0) null else row.getString(name),
                            size = if (size < 0 || row.isNull(size)) null else row.getLong(size),
                        )
                    } else {
                        null
                    }
                } ?: Origin(uri, uri.lastPathSegment, size = null)
            }
        }
    }

    private suspend fun copy(
        origin: Origin,
        target: File,
        maxBytes: Long,
        onProgress: (DownloadProgress?) -> Unit,
    ): AppResult<Unit> {
        if (origin.size != null && origin.size > maxBytes) return TOO_BIG
        return storing(io) {
            val file = open(origin.uri) ?: return@storing AppResult.Err(AppError.NotFound("map file"))
            var done = 0L
            var problem: AppResult.Err? = null
            file.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(BLOCK_BYTES)
                    var count = input.readFully(buffer)
                    // At once, so that nobody waits for the copy of a film.
                    problem = headerOf(buffer) as? AppResult.Err
                    while (count > 0 && problem == null) {
                        ensureActive()
                        output.write(buffer, 0, count)
                        done += count
                        onProgress(origin.size?.let { DownloadProgress(done, it) })
                        if (done > maxBytes) problem = TOO_BIG
                        count = input.readFully(buffer)
                    }
                }
            }
            problem ?: AppResult.Ok(Unit)
        }.flatMap { it }
    }

    /** `null` if it is no longer there, or if the other app takes back its permission. */
    private fun open(uri: Uri): InputStream? =
        try {
            context.contentResolver.openInputStream(uri)
        } catch (_: FileNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }

    /** Less than the buffer only at the end. `readNBytes` is not in all the versions of Android. */
    private fun InputStream.readFully(buffer: ByteArray): Int {
        var count = 0
        while (count < buffer.size) {
            val read = read(buffer, count, buffer.size - count)
            if (read < 0) break
            count += read
        }
        return count
    }

    private fun headerOf(start: ByteArray): AppResult<PmtilesHeader> = decoding { PmtilesHeader.parse(start) }

    /** Checks the whole [map]. What it says about itself is complete once it has its final place. */
    private suspend fun read(
        map: File,
        fileName: String?,
    ): AppResult<(InstalledMap) -> ImportedMap> =
        FileByteSource(map, io).use { source ->
            PmtilesReader.open(source).flatMap { reader ->
                reader.metadata().flatMap { metadata ->
                    val description = MapDescription.parse(metadata)
                    description.kind(reader.header.tileType).flatMap { kind ->
                        val name = fileName?.substringBeforeLast('.')?.trim().orEmpty()
                        val title = name.ifEmpty { description.name?.trim().orEmpty() }.ifEmpty { NAMELESS }
                        val thanks =
                            description.attribution
                                ?.let(::plain)
                                .orEmpty()
                                .ifEmpty { title }
                        val look = MapLook(kind, thanks, description.styleFamily(kind))
                        reader.check().map {
                            val zooms = reader.header.minZoom..reader.header.maxZoom
                            { file -> ImportedMap(title, look, reader.header.bounds, zooms, file) }
                        }
                    }
                }
            }
        }

    /** One line without HTML. It has to fit over the map. */
    private fun plain(attribution: String): String =
        Html
            .fromHtml(attribution, Html.FROM_HTML_MODE_COMPACT)
            .toString()
            .replace(SPACES, " ")
            .trim()
            .take(MAX_ATTRIBUTION)

    private companion object {
        val TOO_BIG = AppResult.Err(AppError.MapAreaTooBig)
        val SPACES = Regex("""\s+""")
        const val BLOCK_BYTES = 1 shl 20
        const val MAX_ATTRIBUTION = 200
        const val NAMELESS = "PMTiles"
    }
}
