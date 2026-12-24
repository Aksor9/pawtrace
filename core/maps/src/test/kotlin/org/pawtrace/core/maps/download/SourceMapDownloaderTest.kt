package org.pawtrace.core.maps.download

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
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.InstalledMap
import org.pawtrace.core.domain.map.MapQuery
import org.pawtrace.core.domain.map.MapRequest
import org.pawtrace.core.domain.map.MapSizes
import org.pawtrace.core.domain.map.RegionBytes
import org.pawtrace.core.maps.catalogue.SourceAddresses
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.maps.pmtiles.Compression
import org.pawtrace.core.maps.pmtiles.FileByteSource
import org.pawtrace.core.maps.pmtiles.MemorySource
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.maps.pmtiles.PmtilesWriter
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.maps.pmtiles.gzipped
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.DatedAddress
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.model.TileFormat
import org.pawtrace.core.model.TileServer
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit.MILLISECONDS
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class SourceMapDownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val world = BoundingBox(LatLonE7.ofDegrees(-85.0, -180.0), LatLonE7.ofDegrees(85.0, 180.0))
    private val clock = FakeClock(Instant.parse("2026-03-02T10:00:00Z"))
    private val web = MockWebServer()

    /** The addresses of the sources need HTTPS, and the server of the test is another one. */
    private val client =
        OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                val local = web.url("/${chain.request().url.host}${chain.request().url.encodedPath}")
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .url(local)
                        .build(),
                )
            }.build()
    private val root by lazy { File(folder.root, "maps") }
    private val downloader by lazy {
        SourceMapDownloader(
            MapFolder(root, Dispatchers.IO),
            MapServer(client, "PawTrace/test", waits = emptyList()),
            SourceAddresses(InMemorySecretStore(), clock),
            InMemorySettingsRepository(),
            Dispatchers.IO,
        )
    }

    /** The maps of the server, by host and path. */
    private val served = HashMap<String, ByteArray>()
    private val asked = CopyOnWriteArrayList<String>()

    /** How many requests get an answer. */
    private var patience = Int.MAX_VALUE

    private val policy = MapSourcePolicy(true, 15, Long.MAX_VALUE, requiresApiKey = false, termsUrl = "https://a.org")
    private val source =
        MapSource(
            id = MapSourceId("basemap"),
            names = mapOf("en" to "Base map"),
            kind = MapSourceKind.VECTOR,
            strategy = DownloadStrategy.PMTILES_EXTRACT,
            urls = listOf("https://daily/{date}", "https://mirror/map"),
            attribution = "© OpenStreetMap",
            license = "ODbL-1.0",
            policy = policy,
            date = DatedAddress("yyyyMMdd", 3),
        )
    private val region =
        OfflineRegion(RegionId("pyrenees"), source.id, source.look, "Pyrenees", world, 0, 5, RegionStatus.DOWNLOADING)
    private val request = MapRequest(region, source, Long.MAX_VALUE)
    private val interrupted = AppResult.Err(AppError.MapDownloadInterrupted)

    @Before
    fun setUp() {
        web.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val address = request.target.removePrefix("/")
                    val count =
                        synchronized(asked) {
                            asked += address
                            asked.size
                        }
                    val map = served[address]
                    return when {
                        // Not at once, so that what was asked for before can arrive.
                        count > patience -> {
                            MockResponse
                                .Builder()
                                .code(503)
                                .headersDelay(100, MILLISECONDS)
                                .build()
                        }

                        address.startsWith(
                            "tiles/",
                        ) -> {
                            MockResponse.Builder().body(Buffer().write(png(address))).build()
                        }

                        map == null -> {
                            MockResponse(code = 404)
                        }

                        else -> {
                            map.part(request.headers["Range"]!!)
                        }
                    }
                }
            }
        web.start()
    }

    private fun png(address: String) = byteArrayOf(-119) + "PNG$address".encodeToByteArray()

    private fun ByteArray.part(range: String): MockResponse {
        val (first, last) = range.removePrefix("bytes=").split("-").map(String::toInt)
        return MockResponse
            .Builder()
            .code(206)
            .addHeader("Content-Range", "bytes $first-$last/$size")
            .body(Buffer().write(this, first, last - first + 1))
            .build()
    }

    @After
    fun tearDown() = web.close()

    /** A map with the tiles of six zooms, about 3 MB. */
    private suspend fun map(seed: Int): ByteArray {
        val file = folder.newFile()
        val random = Random(seed)
        val tileSet = TileSet(TileType.MVT, Compression.GZIP, world, "{}")
        PmtilesWriter.open(file, tileSet, ByteArray(0), Dispatchers.IO).value().use { writer ->
            for (z in 0..5) {
                repeat(1 shl (2 * z)) { i ->
                    writer
                        .add(
                            TileCoord(z, i shr z, i % (1 shl z)),
                            random.nextBytes(random.nextInt(1_900, 2_100)).gzipped(),
                        ).value()
                }
            }
            writer.finish().value()
        }
        return file.readBytes()
    }

    private suspend fun versionOf(map: ByteArray) =
        PmtilesReader
            .open(MemorySource(map))
            .value()
            .header
            .version()

    private suspend fun download(progress: MutableList<DownloadProgress> = ArrayList()): AppResult<Unit> =
        downloader.download(request) { progress += it }

    @Test
    fun `it brings an area, checks it and gives it its place`() =
        runTest {
            served["daily/20260302"] = map(1)
            val progress = ArrayList<DownloadProgress>()
            download(progress).value()
            assertEquals(listOf(0f, 1f), listOf(progress.first().fraction, progress.last().fraction))
            assertEquals(emptyList(), root.listFiles { it.isFile }.orEmpty().toList(), "It is not checked yet")

            val installed = downloader.install(region.id).value()
            val file = File(installed.path)
            val version = versionOf(served.getValue("daily/20260302"))
            assertEquals(InstalledMap(file.path, file.length(), version), installed)
            assertEquals(root, file.parentFile)
            assertEquals(RegionBytes(file.length(), unfinished = 0), downloader.bytesOf(region.id))
            assertEquals(file.length(), downloader.space().usedBytes)
            assertTrue(downloader.space().freeBytes > 0)
            FileByteSource(file, Dispatchers.IO).use { map ->
                assertEquals(
                    1365,
                    PmtilesReader
                        .open(map)
                        .value()
                        .header.addressedTiles,
                )
            }
        }

    @Test
    fun `an update does not touch the map that is on screen`() =
        runTest {
            served["daily/20260302"] = map(1)
            download().value()
            val first = downloader.install(region.id).value()
            val content = File(first.path).readBytes()

            served["daily/20260302"] = map(2)
            assertNotEquals(first.version, downloader.version(source).value())
            download().value()
            val second = downloader.install(region.id).value()
            assertNotEquals(first.path, second.path)
            assertNotEquals(first.version, second.version)
            assertContentEquals(content, File(first.path).readBytes())
        }

    @Test
    fun `the next day it goes on with the same map, although there is a newer one`() =
        runTest {
            served["daily/20260302"] = map(1)
            patience = 5
            assertEquals(interrupted, download())
            val before = downloader.bytesOf(region.id).unfinished
            assertTrue(before > 1 shl 20, "$before bytes arrived")

            clock.advanceBy(1.days)
            served["daily/20260303"] = map(2)
            patience = Int.MAX_VALUE
            asked.clear()
            val progress = ArrayList<DownloadProgress>()
            download(progress).value()
            assertEquals(setOf("daily/20260302"), asked.toSet())
            assertTrue(progress.first().fraction > 0.3f, "It starts at ${progress.first()}")
            assertEquals(versionOf(served.getValue("daily/20260302")), downloader.install(region.id).value().version)
        }

    @Test
    fun `if its address is gone, it starts again with another`() =
        runTest {
            served["daily/20260302"] = map(1)
            patience = 5
            assertEquals(interrupted, download())
            patience = Int.MAX_VALUE
            served.clear()
            served["mirror/map"] = map(2)
            download().value()
            assertEquals(versionOf(served.getValue("mirror/map")), downloader.install(region.id).value().version)
        }

    @Test
    fun `an address that does not answer is left after some attempts`() =
        runTest {
            served["daily/20260302"] = map(1)
            patience = 5
            assertEquals(interrupted, download())
            patience = 0
            repeat(3) {
                asked.clear()
                assertEquals(interrupted, download())
                assertEquals(setOf("daily/20260302"), asked.toSet())
            }
            asked.clear()
            assertEquals(interrupted, download())
            assertTrue("mirror/map" in asked)
        }

    @Test
    fun `what arrives damaged is never installed`() =
        runTest {
            val map = map(1)
            // In the middle of the tiles, so that the directories are right.
            map.fill(0, map.size / 2, map.size / 2 + 4_000)
            served["mirror/map"] = map
            download().value()
            assertEquals(AppResult.Err(AppError.MapFileDamaged), downloader.install(region.id))
            assertEquals(0, downloader.space().usedBytes, "It starts from zero")
        }

    @Test
    fun `what was complete is not asked for again`() =
        runTest {
            served["mirror/map"] = map(1)
            download().value()
            asked.clear()
            download().value()
            assertEquals(emptyList(), asked.toList())
            downloader.install(region.id).value()
        }

    @Test
    fun `it stops at the limit`() =
        runTest {
            served["mirror/map"] = map(1)
            val small = request.copy(maxBytes = 1_000_000)
            assertEquals(AppResult.Err(AppError.MapAreaTooBig), downloader.download(small) {})
        }

    @Test
    fun `a server that gives tiles one by one`() =
        runTest {
            val tiles =
                source.copy(
                    strategy = DownloadStrategy.XYZ_TILES,
                    urls = listOf("https://tiles/{z}/{x}/{y}"),
                    date = null,
                    tiles = TileServer(TileFormat.PNG, mapOf(0 to 100L)),
                )
            val some = MapRequest(region.copy(maxZoom = 2), tiles, Long.MAX_VALUE)
            downloader.download(some) {}.value()
            val installed = downloader.install(region.id).value()
            assertNull(installed.version)
            assertEquals(AppResult.Ok(null), downloader.version(tiles))
            FileByteSource(File(installed.path), Dispatchers.IO).use { map ->
                val reader = PmtilesReader.open(map).value()
                assertEquals("""{"name":"Pyrenees","attribution":"© OpenStreetMap"}""", reader.metadata().value())
                assertContentEquals(png("tiles/2/1/3"), reader.tile(TileCoord(2, 1, 3)).value())
            }
            downloader.discard(region.id, kept = null)
            assertEquals(AppResult.Err(AppError.MapAreaTooBig), downloader.download(some.copy(maxBytes = 1)) {})
        }

    @Test
    fun `a file of the user can not be downloaded`() =
        runTest {
            val own = source.copy(strategy = DownloadStrategy.FILE_IMPORT)
            assertEquals(
                AppResult.Err(AppError.MapNotAvailable),
                downloader.download(request.copy(source = own)) {},
            )
        }

    @Test
    fun `only the files that nobody needs are deleted`() =
        runTest {
            val names = listOf("a.1.pmtiles", "a.2.pmtiles", "b.1.pmtiles", "gone.1.pmtiles")
            val halves = listOf("a.pmtiles.part", "b.pmtiles.part", "gone.origin", "unfinished.pmtiles.notes")
            File(root, "unfinished").mkdirs()
            (names + halves.map { "unfinished/$it" }).forEach { File(root, it).writeText("abc") }
            val a = region.copy(id = RegionId("a"), filePath = File(root, "a.2.pmtiles").path)
            val b =
                region.copy(
                    id = RegionId("b"),
                    status = RegionStatus.COMPLETED,
                    filePath = File(root, "b.1.pmtiles").path,
                )
            downloader.tidy(listOf(a, b))
            val left = root.walk().filter { it.isFile }.map { it.name }
            assertEquals(setOf("a.2.pmtiles", "a.pmtiles.part", "b.1.pmtiles"), left.toSet())
            assertEquals(RegionBytes(3, 3), downloader.bytesOf(a.id))

            downloader.discard(a.id, kept = a.filePath)
            assertEquals(RegionBytes(3, 0), downloader.bytesOf(a.id))
            downloader.discard(a.id, kept = null)
            assertEquals(3, downloader.space().usedBytes)
        }

    @Test
    fun `a broken note about the origin is ignored`() =
        runTest {
            served["mirror/map"] = map(1)
            File(root, "unfinished").mkdirs()
            File(root, "unfinished/pyrenees.origin").writeText("{")
            download().value()
            assertFalse(asked.isEmpty())
        }

    @Test
    fun `the size of an area is known before the download`() =
        runTest {
            served["mirror/map"] = map(1)
            val sizes = downloader.sizes(MapQuery(source, world, maxZoom = 5, Long.MAX_VALUE)).value()
            download().value()
            val file = File(downloader.install(region.id).value().path)
            assertEquals(true to file.length(), sizes.isExact to sizes.byMaxZoom[5])
            assertEquals((0..5).toList(), sizes.byMaxZoom.keys.toList())
        }

    @Test
    fun `without a list of the tiles, their average size gives an estimate`() =
        runTest {
            val averages = mapOf(1 to 100L, 3 to 10L)
            val tiles =
                source.copy(
                    strategy = DownloadStrategy.XYZ_TILES,
                    urls = listOf("https://tiles/{z}/{x}/{y}"),
                    date = null,
                    tiles = TileServer(TileFormat.PNG, averages),
                )
            val sizes = downloader.sizes(MapQuery(tiles, world, maxZoom = 4, maxBytes = 3_000)).value()
            val expected = mapOf(0 to 100L, 1 to 500L, 2 to 2_100L, 3 to 2_740L)
            assertEquals(MapSizes(expected, isExact = false), sizes)
            assertEquals(emptyList(), asked.toList())
            val own = source.copy(strategy = DownloadStrategy.FILE_IMPORT)
            assertEquals(
                AppResult.Err(AppError.MapNotAvailable),
                downloader.sizes(MapQuery(own, world, maxZoom = 4, maxBytes = 3_000)),
            )
        }
}
