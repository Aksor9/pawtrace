package org.pawtrace.core.maps.catalogue

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapCatalogue
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.testing.contract.MapSourceRegistryContract
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import java.io.File
import kotlin.test.assertEquals
import kotlin.time.Duration

class CatalogueMapSourceRegistryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val done = AppResult.Ok(Unit)
    private val web = MockWebServer()

    private fun catalogue(
        revision: Int,
        vararg ids: String,
    ): String {
        val example =
            checkNotNull(
                MapCatalogue.parse(File("../../catalog/map-sources.json").readText()),
            ).sources.first()
        return MapCatalogue(revision, ids.map { example.copy(id = MapSourceId(it)) }).toJson()
    }

    @Before
    fun setUp() = web.start()

    @After
    fun tearDown() = web.close()

    /** The setting only accepts HTTPS, so the client takes its requests to the server of the test. */
    private val client =
        OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                assertEquals(Defaults.MAPS_CATALOG_URL.default, chain.request().url.toString())
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .url(web.url("/catalogue.json"))
                        .build(),
                )
            }.build()

    /** A new one each time, as when the app opens again. */
    private fun registry(bundled: String = catalogue(1, "bundled")) =
        CatalogueMapSourceRegistry(
            bundled = { bundled },
            folder = File(folder.root, "maps"),
            settings = InMemorySettingsRepository(),
            server = MapServer(client, "PawTrace/test", waits = listOf(Duration.ZERO)),
            io = Dispatchers.IO,
        )

    private suspend fun MapSourceRegistry.ids() = sources.first().map { it.id.value }

    private fun answer(
        text: String,
        code: Int = 200,
    ) = web.enqueue(
        MockResponse
            .Builder()
            .code(code)
            .body(text)
            .build(),
    )

    @Test
    fun `it meets the contract`() {
        val cases = MapSourceRegistryContract.cases { registry().also { answer(catalogue(2, "bundled", "new")) } }
        cases.forEach { case ->
            File(folder.root, "maps").deleteRecursively()
            case.run()
        }
    }

    @Test
    fun `a new catalogue replaces the previous one, also the next time`() =
        runTest {
            val registry = registry()
            assertEquals(listOf("bundled"), registry.ids())
            answer(catalogue(2, "bundled", "new"))
            assertEquals(done, registry.refresh())
            assertEquals(listOf("bundled", "new"), registry.ids())
            assertEquals(listOf("bundled", "new"), registry().ids())
        }

    @Test
    fun `a catalogue that is not valid is rejected, and the previous one stays`() =
        runTest {
            answer(catalogue(2, "previous"))
            assertEquals(done, registry().refresh())
            val valid = catalogue(3, "new")
            val invalid = AppResult.Err(AppError.MapCatalogueInvalid)
            listOf("", "<html>Welcome</html>", valid.dropLast(9), valid.padEnd((1 shl 20) + 1)).forEach { text ->
                answer(text)
                assertEquals(invalid, registry().refresh(), text.take(30))
                assertEquals(listOf("previous"), registry().ids())
            }
            answer("", code = 404)
            assertEquals(AppResult.Err(AppError.MapNotAvailable), registry().refresh())
            assertEquals(listOf("previous"), registry().ids())
        }

    @Test
    fun `an old copy does not replace a newer one`() =
        runTest {
            answer(catalogue(3, "old"))
            assertEquals(done, registry(bundled = catalogue(4, "newest")).refresh())
            assertEquals(listOf("newest"), registry(bundled = catalogue(4, "newest")).ids())
        }

    @Test
    fun `after an update, the catalogue of the app can be the newest`() =
        runTest {
            answer(catalogue(2, "downloaded"))
            assertEquals(done, registry().refresh())
            assertEquals(listOf("downloaded"), registry().ids())
            assertEquals(listOf("bundled"), registry(bundled = catalogue(3, "bundled")).ids())
        }

    @Test
    fun `the sources of the user are there the next time`() =
        runTest {
            val own = checkNotNull(MapCatalogue.parse(catalogue(1, "own"))).sources.first()
            assertEquals(done, registry().add(own, areTermsAccepted = true))
            assertEquals(listOf("bundled", "own"), registry().ids())
            answer(catalogue(2, "bundled", "own"))
            val registry = registry()
            assertEquals(done, registry.refresh())
            assertEquals(listOf("bundled", "own"), registry.ids(), "Each one only once")
        }

    @Test
    fun `a damaged file does not stop the app`() =
        runTest {
            val maps = File(folder.root, "maps").apply { mkdirs() }
            File(maps, "catalogue.json").writeText("{")
            File(maps, "own-sources.json").writeText("{")
            assertEquals(listOf("bundled"), registry().ids())
        }

    @Test
    fun `a phone that can not write`() =
        runTest {
            File(folder.root, "maps").writeText("This is not a folder")
            answer(catalogue(2, "new"))
            val registry = registry()
            assertEquals(AppResult.Err(AppError.Storage("save map sources")), registry.refresh())
            assertEquals(listOf("bundled"), registry.ids())
        }
}
