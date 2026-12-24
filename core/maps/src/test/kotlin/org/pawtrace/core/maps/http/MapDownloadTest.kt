package org.pawtrace.core.maps.http

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.maps.pmtiles.ByteSource
import org.pawtrace.core.maps.pmtiles.Compression
import org.pawtrace.core.maps.pmtiles.MemorySource
import org.pawtrace.core.maps.pmtiles.PmtilesExtractor
import org.pawtrace.core.maps.pmtiles.PmtilesHeader
import org.pawtrace.core.maps.pmtiles.PmtilesWriter
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration

/** Takes an area from a server that fails in many ways. */
class MapDownloadTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val world = BoundingBox(LatLonE7.ofDegrees(-90.0, -180.0), LatLonE7.ofDegrees(90.0, 180.0))
    private val interrupted = AppResult.Err(AppError.MapDownloadInterrupted)
    private val web = MockWebServer()
    private val client = OkHttpClient()
    private val server = MapServer(client, "PawTrace/test", waits = listOf(Duration.ZERO, Duration.ZERO))
    private val target by lazy { File(folder.root, "map.pmtiles") }

    /** What the server has, and what has to arrive. */
    private lateinit var original: ByteArray
    private lateinit var expected: ByteArray

    /** The ranges that were asked for. */
    private val asked = CopyOnWriteArrayList<IntRange>()

    /** Changes the answer to a request, from its position. */
    private var trouble: MockResponse.Builder.(Int) -> Unit = {}

    @Before
    fun setUp() =
        runTest {
            // 6 MB of tiles, so that there are several blocks.
            val file = folder.newFile()
            val random = Random(3)
            val tileSet = TileSet(TileType.PNG, Compression.NONE, world, "{}")
            PmtilesWriter.open(file, tileSet, ByteArray(0), Dispatchers.IO).value().use { writer ->
                repeat(64 * 64) { writer.add(TileCoord(6, it / 64, it % 64), random.nextBytes(1500)).value() }
                writer.finish().value()
            }
            original = file.readBytes()
            download(MemorySource(original)).value()
            expected = target.readBytes()
            assertTrue(target.delete())
            web.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest) = answer(request)
                }
            web.start()
        }

    @After
    fun tearDown() = web.close()

    private fun answer(request: RecordedRequest): MockResponse {
        assertEquals("PawTrace/test", request.headers["User-Agent"])
        val (first, last) =
            request.headers["Range"]!!
                .removePrefix("bytes=")
                .split("-")
                .map(String::toInt)
        val position =
            synchronized(asked) {
                asked += first..last
                asked.size
            }
        return MockResponse
            .Builder()
            .code(206)
            .addHeader("Content-Range", "bytes $first-$last/${original.size}")
            .addHeader("ETag", "\"one\"")
            .body(Buffer().write(original, first, last - first + 1))
            .apply { trouble(position) }
            .build()
    }

    /** As when the app opens again: nothing is left in memory. */
    private suspend fun download(
        source: ByteSource = HttpByteSource(web.url("/world.pmtiles"), server),
        onProgress: (Long) -> Unit = {},
    ): AppResult<PmtilesHeader> {
        val extractor = PmtilesExtractor(source, concurrency = 2, Dispatchers.IO)
        return when (val plan = extractor.plan(world, 0..15, Long.MAX_VALUE)) {
            is AppResult.Ok -> extractor.download(plan.value, target, onProgress)
            is AppResult.Err -> plan
        }
    }

    private fun assertComplete() {
        assertContentEquals(expected, target.readBytes())
        assertEquals(listOf(target.name), folder.root.list { _, name -> name.startsWith("map") }?.toList())
    }

    private fun bytesAsked(): Int = asked.sumOf { it.last - it.first + 1 }

    @Test
    fun `without trouble it takes each thing once`() =
        runTest {
            download().value()
            assertComplete()
            assertTrue(asked.size > 8 && bytesAsked() < original.size + 1000, "${asked.size}: ${bytesAsked()}")
        }

    @Test
    fun `if it is cut half-way, it continues where it was`() =
        runTest {
            trouble = { if (it > 7) code(503) }
            assertEquals(interrupted, download())
            assertTrue(!target.exists(), "A map that is not complete can not be seen")
            asked.clear()
            trouble = {}
            val progress = ArrayList<Long>()
            download(onProgress = progress::add).value()
            assertComplete()
            assertTrue(bytesAsked() < original.size * 3 / 4, "It asked again for ${bytesAsked()}")
            assertTrue(progress.first() > 0 && progress.zipWithNext { a, b -> a < b }.all { it })
        }

    @Test
    fun `a note that was half written does not count`() =
        runTest {
            trouble = { if (it > 7) code(503) }
            assertEquals(interrupted, download())
            val notes = File("${target.path}.notes")
            assertTrue(notes.length() > 34, "There was at least one")
            notes.writeBytes(notes.readBytes().dropLast(3).toByteArray())
            trouble = {}
            download().value()
            assertComplete()
        }

    @Test
    fun `if the notes are of another map, it starts again`() =
        runTest {
            File("${target.path}.part").writeText("something else")
            File("${target.path}.notes").writeText("something else, longer than the key of a map")
            download().value()
            assertComplete()
        }

    @Test
    fun `without the file, the notes are worth nothing`() =
        runTest {
            trouble = { if (it > 7) code(503) }
            assertEquals(interrupted, download())
            assertTrue(File("${target.path}.part").delete())
            trouble = {}
            download().value()
            assertComplete()
        }

    @Test
    fun `it can be cancelled, and continues another day`() =
        runTest {
            val second = CompletableDeferred<Unit>()
            val reached = ArrayList<Long>()
            trouble = { if (it > 7) onResponseBody(SocketEffect.Stall) }
            val work =
                async(Dispatchers.IO) {
                    download {
                        reached += it
                        if (it > 0) second.complete(Unit)
                    }
                }
            second.await()
            work.cancelAndJoin()
            trouble = {}
            val progress = ArrayList<Long>()
            download(onProgress = progress::add).value()
            assertComplete()
            assertEquals(reached.last(), progress.first())
        }

    @Test
    fun `short cuts are not noticed`() =
        runTest {
            trouble = {
                when (it) {
                    1 -> code(500)
                    3 -> onResponseStart(SocketEffect.CloseSocket())
                    5, 7 -> onResponseBody(SocketEffect.CloseSocket())
                }
            }
            download().value()
            assertComplete()
        }

    @Test
    fun `a server that gives only whole files`() =
        runTest {
            trouble = { code(200) }
            assertEquals(AppResult.Err(AppError.MapRangesNotAllowed), download())
            assertEquals(1, asked.size, "To insist does not help")
        }

    @Test
    fun `each refusal has its error`() =
        runTest {
            mapOf(
                404 to AppError.MapNotAvailable,
                401 to AppError.MapAccessDenied,
                403 to AppError.MapAccessDenied,
                416 to AppError.MapFileDamaged,
                429 to AppError.MapDownloadInterrupted,
            ).forEach { (code, error) ->
                trouble = { code(code) }
                asked.clear()
                assertEquals(AppResult.Err(error), download(), "$code")
                assertEquals(1, asked.size, "$code: to insist does not help")
            }
        }

    @Test
    fun `a file that changes during the download`() =
        runTest {
            trouble = { if (it > 7) setHeader("ETag", "\"two\"") }
            assertEquals(interrupted, download())
        }

    @Test
    fun `an answer with another part of the file`() =
        runTest {
            trouble = { setHeader("Content-Range", "bytes 5-131/${original.size}") }
            assertEquals(AppResult.Err(AppError.MapFileDamaged), download())
        }

    @Test
    fun `there is no server`() =
        runTest {
            web.close()
            assertEquals(interrupted, download())
        }
}
