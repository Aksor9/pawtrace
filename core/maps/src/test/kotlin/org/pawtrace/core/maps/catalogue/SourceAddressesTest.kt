package org.pawtrace.core.maps.catalogue

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapCatalogue
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.maps.http.HttpByteSource
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.maps.pmtiles.PmtilesExtractor
import org.pawtrace.core.maps.pmtiles.referenceFile
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.DatedAddress
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.InMemorySecretStore
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration
import kotlin.time.Instant

class SourceAddressesTest {
    private val secrets = InMemorySecretStore()
    private val clock = FakeClock(Instant.parse("2026-03-02T23:30:00Z"))
    private val addresses = SourceAddresses(secrets, clock)
    private val example =
        checkNotNull(MapCatalogue.parse(File("../../catalog/map-sources.json").readText())).sources.first()

    /** The addresses that were tried, in order. */
    private val tried = ArrayList<String>()

    private fun source(vararg urls: String): MapSource = example.copy(urls = urls.map { "https://$it" })

    private suspend fun MapSource.attempt(
        vararg answers: Pair<String, AppError>,
        preferred: String? = null,
    ): AppResult<String> {
        tried.clear()
        return addresses.firstThatWorks(this, preferred?.let { "https://$it" }) { found ->
            val address = found.url.removePrefix("https://")
            tried += address
            answers.toMap()[address]?.let { AppResult.Err(it) } ?: AppResult.Ok(address)
        }
    }

    @Test
    fun `if the first address returns an error, the download uses the second`() =
        runTest {
            val file = referenceFile("leaf-directories")
            MockWebServer().use { web ->
                web.dispatcher =
                    object : Dispatcher() {
                        override fun dispatch(request: RecordedRequest): MockResponse {
                            if (request.target == "/first") return MockResponse(code = 500)
                            val (first, last) =
                                request.headers["Range"]!!
                                    .removePrefix("bytes=")
                                    .split("-")
                                    .map(String::toInt)
                            return MockResponse
                                .Builder()
                                .code(206)
                                .addHeader("Content-Range", "bytes $first-$last/${file.size}")
                                .body(Buffer().write(file, first, last - first + 1))
                                .build()
                        }
                    }
                web.start()
                val server = MapServer(OkHttpClient(), "PawTrace/test", waits = emptyList())
                val area = BoundingBox(LatLonE7.ofDegrees(30.0, -20.0), LatLonE7.ofDegrees(55.0, 15.0))
                val plan =
                    addresses.firstThatWorks(source("first", "second")) { address ->
                        tried += address.url
                        val local = web.url(address.url.toHttpUrl().host)
                        PmtilesExtractor(HttpByteSource(local, server), 2, Dispatchers.IO).plan(area, 2..6, 1 shl 20)
                    }
                assertEquals(listOf("https://first", "https://second"), tried)
                assertEquals(1500, plan.value().downloadBytes / 100 * 100)
            }
        }

    @Test
    fun `the newest version that exists`() =
        runTest {
            val dated = source("a/{date}", "b").copy(date = DatedAddress("yyyyMMdd", 3))
            val missing = AppError.MapNotAvailable
            assertEquals(AppResult.Ok("a/20260302"), dated.attempt())
            assertEquals(AppResult.Ok("a/20260228"), dated.attempt("a/20260302" to missing, "a/20260301" to missing))
            assertEquals(
                AppResult.Ok("b"),
                dated.attempt(*listOf("0302", "0301", "0228", "0227").map { "a/2026$it" to missing }.toTypedArray()),
            )
            assertEquals(5, tried.size)
        }

    @Test
    fun `without the server, it does not try each date`() =
        runTest {
            val dated = source("a/{date}", "b").copy(date = DatedAddress("yyyyMMdd", 7))
            assertEquals(AppResult.Ok("b"), dated.attempt("a/20260302" to AppError.MapDownloadInterrupted))
            assertEquals(listOf("a/20260302", "b"), tried)
        }

    @Test
    fun `what is not a fault of the address is not tried again`() =
        runTest {
            listOf(AppError.MapAreaTooBig, AppError.MapAreaEmpty, AppError.Storage("write map")).forEach {
                assertEquals(AppResult.Err(it), source("a", "b").attempt("a" to it))
                assertEquals(listOf("a"), tried)
            }
        }

    @Test
    fun `if none works, it says the error that can go away`() =
        runTest {
            val interrupted = AppError.MapDownloadInterrupted
            val missing = AppError.MapNotAvailable
            val source = source("a", "b")
            assertEquals(AppResult.Err(interrupted), source.attempt("a" to missing, "b" to interrupted))
            assertEquals(AppResult.Err(interrupted), source.attempt("a" to interrupted, "b" to missing))
            assertEquals(AppResult.Err(missing), source.attempt("a" to missing, "b" to AppError.MapFileDamaged))
        }

    @Test
    fun `a download goes on where it began`() =
        runTest {
            val source = source("a/{date}", "b").copy(date = DatedAddress("yyyyMMdd", 3))
            val yesterday = "a/20260301"
            assertEquals(AppResult.Ok(yesterday), source.attempt(preferred = yesterday))

            // In another place there can be another version of the map, and it would have to start again.
            val interrupted = AppError.MapDownloadInterrupted
            assertEquals(AppResult.Err(interrupted), source.attempt(yesterday to interrupted, preferred = yesterday))
            assertEquals(listOf(yesterday), tried)

            val missing = AppError.MapNotAvailable
            assertEquals(AppResult.Ok("a/20260302"), source.attempt(yesterday to missing, preferred = yesterday))
        }

    @Test
    fun `the name of an address does not have the key`() =
        runTest {
            val source = source("a?key={key}").run { copy(policy = policy.copy(requiresApiKey = true)) }
            secrets.write(MapKeys.nameOf(source.id), Secret("abc")).value()
            val (name, text) = addresses.firstThatWorks(source) { AppResult.Ok(it.name to "$it") }.value()
            assertEquals("https://a?key={key}", name)
            assertFalse("abc" in text)
        }

    @Test
    fun `the key of the user goes in the address only to download`() =
        runTest {
            val source =
                source("a?key={key}", "b").run { copy(policy = policy.copy(requiresApiKey = true)) }
            assertEquals(AppResult.Err(AppError.MapAccessDenied), source.attempt())
            assertEquals(emptyList(), tried, "Without a key there is nothing to ask for")
            secrets.write(MapKeys.nameOf(source.id), Secret("a&b c")).value()
            assertEquals(AppResult.Ok("a?key=a%26b+c"), source.attempt())
        }
}
