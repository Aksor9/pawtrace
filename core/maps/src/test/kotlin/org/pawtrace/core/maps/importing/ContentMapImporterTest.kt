package org.pawtrace.core.maps.importing

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.ImportedMap
import org.pawtrace.core.domain.map.MapFileRequest
import org.pawtrace.core.maps.download.MapFolder
import org.pawtrace.core.maps.pmtiles.Compression
import org.pawtrace.core.maps.pmtiles.PmtilesWriter
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.maps.pmtiles.gzipped
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.RegionId
import org.robolectric.Robolectric
import java.io.File
import java.io.FileNotFoundException
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ContentMapImporterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val root by lazy { File(folder.root, "maps") }
    private val files by lazy { MapFolder(root, Dispatchers.IO) }
    private val importer by lazy { ContentMapImporter(context, files, Dispatchers.IO) }
    private val area = BoundingBox(LatLonE7.ofDegrees(42.0, 0.0), LatLonE7.ofDegrees(43.0, 1.0))
    private val id = RegionId("mine")
    private val kept = ArrayList<ImportedMap>()

    /** What another app gives when the user picks one of its files. */
    class OtherApp : ContentProvider() {
        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? {
            val file = File(uri.path.orEmpty())
            // This is how some apps answer.
            if ("silent" in file.name) return null
            return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
                addRow(arrayOf<Any?>(file.name, file.length().takeIf { "cloud" !in file.name }))
            }
        }

        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor {
            val file = File(uri.path.orEmpty())
            if (!file.exists()) throw FileNotFoundException()
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0
    }

    private fun addressOf(file: File): String {
        Robolectric.setupContentProvider(OtherApp::class.java, "other.app")
        return "content://other.app${file.path}"
    }

    private suspend fun map(
        name: String,
        type: TileType,
        metadata: String,
    ): File {
        val file = folder.newFile(name)
        val compression = if (type == TileType.MVT) Compression.GZIP else Compression.NONE
        val tile = if (type == TileType.PNG) byteArrayOf(-119) + "PNG".encodeToByteArray() else ByteArray(9)
        PmtilesWriter
            .open(file, TileSet(type, compression, area, metadata), ByteArray(0), Dispatchers.IO)
            .value()
            .use { writer ->
                writer.add(TileCoord(5, 16, 11), if (type == TileType.MVT) tile.gzipped() else tile).value()
                writer.add(TileCoord(7, 64, 47), if (type == TileType.MVT) tile.gzipped() else tile).value()
                writer.finish().value()
            }
        return file
    }

    private suspend fun import(
        file: File,
        maxBytes: Long = Long.MAX_VALUE,
        progress: MutableList<DownloadProgress?> = ArrayList(),
        keep: suspend (ImportedMap) -> AppResult<Unit> = { AppResult.Ok(Unit).also { _ -> kept += it } },
    ): AppResult<Unit> = importer.import(MapFileRequest(id, addressOf(file), maxBytes), { progress += it }, keep)

    private fun left() = root.walk().filter { it.isFile }.toList()

    private suspend fun kindOf(
        type: TileType,
        metadata: String,
    ): Any {
        kept.clear()
        val result = import(map("map-${System.nanoTime()}.pmtiles", type, metadata))
        return if (result is AppResult.Err) result.error else kept.single().look.kind
    }

    private fun layers(field: String) =
        listOf(
            "earth",
            "landuse",
            "roads",
            "places",
            "water",
        ).joinToString { """{"id":"$it","fields":{"$field":"String"}}""" }

    @Test
    fun `a map of Protomaps is ready, with its name and its thanks`() =
        runTest {
            val thanks = """<a href=\"https://osm.org\" target=\"_blank\">&copy; OpenStreetMap</a>"""
            val metadata = """{"name":"Protomaps Basemap","attribution":"$thanks","vector_layers":[${layers(
                "kind",
            )}]}"""
            val file = map("Pirineo central.pmtiles", TileType.MVT, metadata)
            val progress = ArrayList<DownloadProgress?>()
            import(file, progress = progress).value()

            val map = kept.single()
            assertEquals("Pirineo central", map.name)
            assertEquals(MapLook(MapSourceKind.VECTOR, "© OpenStreetMap", MapLook.PROTOMAPS_V4), map.look)
            assertEquals(area to 5..7, map.bounds to map.zooms)
            assertEquals(File(map.file.path), left().single())
            assertContentEquals(file.readBytes(), File(map.file.path).readBytes())
            assertEquals(file.length() to null, map.file.sizeBytes to map.file.version)
            assertEquals(listOf(DownloadProgress(file.length(), file.length())), progress.toList())
        }

    @Test
    fun `an app that says nothing about its file`() =
        runTest {
            val progress = ArrayList<DownloadProgress?>()
            import(map("silent.pmtiles", TileType.PNG, "not json"), progress = progress).value()
            assertEquals("silent" to "silent", kept.single().run { name to look.attribution })
            assertEquals(listOf(null), progress.toList())
            import(map("cloud.pmtiles", TileType.PNG, "{}")).value()
            assertEquals("cloud", kept.last().name)
        }

    @Test
    fun `it knows what it can draw`() =
        runTest {
            assertEquals(MapSourceKind.RASTER, kindOf(TileType.PNG, "{}"))
            assertEquals(MapSourceKind.ELEVATION, kindOf(TileType.PNG, """{"encoding":"terrarium"}"""))
            val unsupported = AppError.MapFileUnsupported
            assertEquals(unsupported, kindOf(TileType.PNG, """{"encoding":"mapbox"}"""))
            assertEquals(unsupported, kindOf(TileType.MVT, """{"vector_layers":[{"id":"transportation"}]}"""))
            assertEquals(unsupported, kindOf(TileType.MVT, """{"vector_layers":[${layers("pmap:kind")}]}"""))
            assertEquals(unsupported, kindOf(TileType.MLT, """{"vector_layers":[${layers("kind")}]}"""))
        }

    @Test
    fun `what is not a map leaves nothing behind`() =
        runTest {
            val film = folder.newFile("film.mp4").apply { writeBytes(ByteArray(3 shl 20)) }
            val progress = ArrayList<DownloadProgress?>()
            assertEquals(AppResult.Err(AppError.MapFileDamaged), import(film, progress = progress))
            assertTrue(progress.size <= 1, "It is not copied to the end")
            val whole = map("whole.pmtiles", TileType.PNG, "{}")
            val cut = folder.newFile("cut.pmtiles").apply { writeBytes(whole.readBytes().copyOf(200)) }
            assertEquals(AppResult.Err(AppError.MapFileDamaged), import(cut))
            val gone = AppResult.Err(AppError.NotFound("map file"))
            assertEquals(gone, import(File(folder.root, "silent-gone.pmtiles")))
            assertEquals(emptyList(), left())
            assertEquals(emptyList(), kept.toList())
        }

    @Test
    fun `a file over the limit is not copied, although nobody says its size`() =
        runTest {
            val tooBig = AppResult.Err(AppError.MapAreaTooBig)
            assertEquals(tooBig, import(map("big.pmtiles", TileType.PNG, "{}"), maxBytes = 100))
            assertEquals(tooBig, import(map("cloud.pmtiles", TileType.PNG, "{}"), maxBytes = 100))
            assertEquals(emptyList(), left())
        }

    @Test
    fun `until it is kept nobody takes it for a leftover, and if it is not kept it goes away`() =
        runTest {
            val file = map("map.pmtiles", TileType.PNG, "{}")
            val full = AppResult.Err(AppError.Storage("full"))
            val result =
                import(file) {
                    files.tidy(emptyList())
                    assertEquals(1, left().size)
                    full
                }
            assertEquals(full, result)
            assertEquals(emptyList(), left())

            val started = CompletableDeferred<Unit>()
            val job =
                launch {
                    import(file) {
                        started.complete(Unit)
                        awaitCancellation()
                    }
                }
            started.await()
            job.cancelAndJoin()
            assertEquals(emptyList(), left())
        }
}
