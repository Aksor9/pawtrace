package org.pawtrace.core.maps.http

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.maps.pmtiles.Compression
import org.pawtrace.core.maps.pmtiles.FileByteSource
import org.pawtrace.core.maps.pmtiles.PmtilesHeader
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourcePolicy
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

class XyzTileDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val world = BoundingBox(LatLonE7.ofDegrees(-85.0, -180.0), LatLonE7.ofDegrees(85.0, 180.0))
    private val tileSet = TileSet(TileType.PNG, Compression.NONE, world, """{"attribution":"© Nobody"}""")
    private val web = MockWebServer()
    private val server =
        MapServer(OkHttpClient(), "PawTrace/test", waits = listOf(Duration.ZERO, Duration.ZERO))
    private val target by lazy { File(folder.root, "map.pmtiles") }

    /** The paths that were asked for. */
    private val asked = CopyOnWriteArrayList<String>()
    private val now = AtomicInteger()
    private val atMost = AtomicInteger()

    /** Changes the answer to a request, from its position. Several arrive at once, so it says nothing of the tile. */
    private var trouble: MockResponse.Builder.(Int) -> Unit = {}

    /** The tiles that the server does not have, with the code that it answers. */
    private var missing: Map<String, Int> = emptyMap()

    @Before
    fun setUp() {
        web.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    atMost.accumulateAndGet(now.incrementAndGet(), ::maxOf)
                    assertEquals("PawTrace/test", request.headers["User-Agent"])
                    val position =
                        synchronized(asked) {
                            asked += request.target
                            asked.size
                        }
                    Thread.sleep(2)
                    val answer = MockResponse.Builder().body(Buffer().write(png(request.target)))
                    missing[request.url.encodedPath]?.let { answer.code(it).body("") }
                    return answer.apply { trouble(position) }.build().also { now.decrementAndGet() }
                }
            }
        web.start()
    }

    @After
    fun tearDown() = web.close()

    /** 100 bytes that say which tile it is. */
    private fun png(path: String) = (byteArrayOf(-119) + "PNG$path".encodeToByteArray()).copyOf(100)

    private fun source(
        maxZoom: Int = 15,
        maxBytes: Long = Long.MAX_VALUE,
        isAllowed: Boolean = true,
        key: String = "secret",
    ) = XyzSource(
        MapSourceId("test"),
        web.url("/").toString() + "{z}/{x}/{y}.png?key=" + key,
        MapSourcePolicy(isAllowed, maxZoom, maxBytes, requiresApiKey = true, termsUrl = "https://example.org"),
    )

    private suspend fun download(
        source: XyzSource = source(),
        zooms: IntRange = 0..3,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): AppResult<PmtilesHeader> =
        XyzTileDownloader(server, concurrency = 3, Dispatchers.IO).download(source, tileSet, zooms, target, onProgress)

    @Test
    fun `it makes one map with all the tiles`() =
        runTest {
            val progress = ArrayList<Pair<Long, Long>>()
            val header = download { done, all -> progress += done to all }.value()
            assertEquals((0L..85L).map { it to 85L }, progress)
            assertEquals(
                listOf(0L, 3L, 85L),
                with(header) { listOf(minZoom.toLong(), maxZoom.toLong(), addressedTiles) },
            )
            FileByteSource(target, Dispatchers.IO).use { map ->
                val reader = PmtilesReader.open(map).value()
                assertEquals(tileSet.metadata, reader.metadata().value())
                val tile = reader.tile(TileCoord(3, 6, 2)).value()
                assertContentEquals(png("/3/6/2.png?key=secret"), tile)
            }
            assertEquals(85, asked.toSet().size)
            assertTrue(atMost.get() in 2..3, "${atMost.get()} at the same time")
        }

    @Test
    fun `if it is cut half-way, it continues where it was`() =
        runTest {
            trouble = { if (it > 40) code(503) }
            assertEquals(AppResult.Err(AppError.MapDownloadInterrupted), download())
            assertTrue(!target.exists(), "A map that is not complete can not be seen")
            val before = asked.take(40).toSet()
            asked.clear()
            trouble = {}
            // Another key of the user does not change the map.
            download(source(key = "new")).value()
            val again = asked.map { it.replace("new", "secret") }.filter { it in before }
            assertTrue(again.size <= 3, "It asked again for $again")
            assertEquals(85, before.size + asked.size - again.size)
        }

    @Test
    fun `a short cut is not noticed`() =
        runTest {
            trouble = { if (it % 10 == 0) code(500) }
            download().value()
            assertTrue(asked.size > 85)
        }

    @Test
    fun `it never goes beyond the policy of the source`() =
        runTest {
            val tooBig = AppResult.Err(AppError.MapAreaTooBig)
            assertEquals(tooBig, download(source(maxZoom = 2), zooms = 0..3))
            assertEquals(tooBig, download(source(maxBytes = 84)), "There are more tiles than bytes")
            assertEquals(AppResult.Err(AppError.MapAccessDenied), download(source(isAllowed = false)))
            assertEquals(emptyList(), asked, "It knew it without asking for anything")

            assertEquals(tooBig, download(source(maxBytes = 2000)))
            assertTrue(asked.size <= 20 + 3, "It stopped as soon as it knew: ${asked.size}")
            assertEquals(tooBig, download(source(maxBytes = 85 * 100)), "The directories count too")
            assertTrue(!target.exists())
        }

    @Test
    fun `the tiles that the server does not have are left out`() =
        runTest {
            missing = mapOf("/0/0/0.png" to 404, "/1/0/0.png" to 204)
            assertEquals(83, download().value().addressedTiles)
            FileByteSource(target, Dispatchers.IO).use { map ->
                assertNull(
                    PmtilesReader
                        .open(map)
                        .value()
                        .tile(TileCoord(0, 0, 0))
                        .value(),
                )
            }
        }

    @Test
    fun `a wrong address is not asked for thousands of tiles`() =
        runTest {
            trouble = { code(404) }
            assertEquals(AppResult.Err(AppError.MapNotAvailable), download(zooms = 0..9))
            assertTrue(asked.size < 60, "${asked.size}")
        }

    @Test
    fun `a page is not a tile`() =
        runTest {
            trouble = { body("<html>Welcome to the WiFi of the refuge</html>") }
            assertEquals(AppResult.Err(AppError.MapFileUnsupported), download())
        }

    @Test
    fun `a wrong key`() =
        runTest {
            trouble = { code(403) }
            assertEquals(AppResult.Err(AppError.MapAccessDenied), download())
            assertTrue("secret" !in source().toString())
        }
}
