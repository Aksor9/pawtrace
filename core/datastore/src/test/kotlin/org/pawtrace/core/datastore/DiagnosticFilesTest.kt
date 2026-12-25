package org.pawtrace.core.datastore

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.Base64
import javax.crypto.KeyGenerator
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.LogRecord
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.diagnostics.LoggedEvent
import org.pawtrace.core.domain.diagnostics.PhoneInfo
import org.pawtrace.core.domain.diagnostics.SupportLogs
import org.pawtrace.core.domain.diagnostics.SupportRecords
import org.pawtrace.core.domain.diagnostics.SupportReport
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPacketLog
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository

/** What the app writes down about itself (RNF-OBS-01). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DiagnosticFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = FakeClock(Samples.START)
    private val masker = SecretMasker()
    private val android = Thread.getDefaultUncaughtExceptionHandler()
    private val eventFile get() = File(folder.root, "events.jsonl")
    private val crashFile get() = File(folder.root, "crash.json")

    @After
    fun restore() = Thread.setDefaultUncaughtExceptionHandler(android)

    private fun record(text: String) = LogRecord(LogLevel.INFO, "test", text, stackTrace = null)

    private fun TestScope.eventLog(limits: Flow<Int> = flowOf(100)) =
        FileEventLog(eventFile, clock).also { log ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { log.run(limits) }
        }

    private fun TestScope.crashes(version: String = "1.0") =
        FileCrashReports(crashFile, version, masker, clock, UnconfinedTestDispatcher(testScheduler))

    private suspend fun FileEventLog.texts() = events.first().map { it.record.message }

    @Test
    fun `the events are there the next time that the app starts`() =
        runTest {
            val failure = LogRecord(LogLevel.ERROR, "maps", "It said 'no'\nand left", "java.lang.Error at Maps.kt")
            eventLog().write(failure)
            clock.advanceBy(3.minutes)
            val next = eventLog()
            next.write(record("Again"))
            val expected =
                listOf(LoggedEvent(Samples.START, failure), LoggedEvent(Samples.START + 3.minutes, record("Again")))
            assertEquals(expected, next.events.first())
            assertEquals(expected, eventLog().events.first())
        }

    @Test
    fun `what happens before the file is ready is not lost`() =
        runTest {
            val log = FileEventLog(eventFile, clock)
            log.write(record("Started"))
            assertEquals(emptyList(), log.texts())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { log.run(flowOf(100)) }
            assertEquals(listOf("Started"), log.texts())
        }

    @Test
    fun `the oldest events make room for the others, also in the file`() =
        runTest {
            val limits = MutableStateFlow(10)
            val log = eventLog(limits)
            repeat(25) { log.write(record("$it")) }
            assertEquals((15..24).map(Int::toString), log.texts())
            // Not each time, because it has to be written again as a whole.
            assertEquals(14, eventFile.readLines().size)
            limits.value = 3
            assertEquals(listOf("22", "23", "24"), log.texts())
            assertEquals(3, eventFile.readLines().size)
        }

    @Test
    fun `a line that was cut does not take the others with it`() =
        runTest {
            eventLog().write(record("Whole"))
            eventFile.appendText("{\"at\":17672")
            assertEquals(listOf("Whole"), eventLog().texts())
        }

    @Test
    fun `without room in the phone, the events are only in the memory`() =
        runTest {
            eventFile.mkdirs()
            val log = eventLog()
            log.write(record("Full"))
            log.save()
            assertEquals(listOf("Full"), log.texts())
        }

    @Test
    fun `a failure stays with what was not written yet, and Android knows it too`() =
        runTest {
            val told = mutableListOf<Throwable>()
            Thread.setDefaultUncaughtExceptionHandler { _, error -> told += error }
            val log = FileEventLog(eventFile, clock)
            val reports = crashes(version = "1.0")
            assertNull(reports.last.first())
            reports.watch(onFailure = log::save)
            log.write(record("The last thing"))
            val error = IllegalStateException("Broken")
            Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), error)
            assertEquals(listOf<Throwable>(error), told)

            assertEquals(listOf("The last thing"), eventLog().texts())
            val next = crashes(version = "1.1")
            val report = checkNotNull(next.last.first())
            assertEquals(listOf(Samples.START, "1.0", false), listOf(report.at, report.version, report.isSeen))
            assertContains(report.stackTrace, "IllegalStateException: Broken")

            next.markSeen()
            assertEquals(report.copy(isSeen = true), next.last.first())
            assertEquals(report.copy(isSeen = true), crashes().last.first(), "The next time too")
        }

    @Test
    fun `a failure while it writes the failure does not hide the first one`() =
        runTest {
            val told = mutableListOf<Throwable>()
            Thread.setDefaultUncaughtExceptionHandler { _, error -> told += error }
            crashes().watch(onFailure = { error("Worse") })
            val error = IllegalStateException("Broken")
            assertFailsWith<IllegalStateException>("On a phone the app is dead by then") {
                Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), error)
            }
            assertEquals(listOf<Throwable>(error), told)
        }

    @Test
    fun `a damaged report is as none`() =
        runTest {
            crashFile.writeText("{")
            val reports = crashes()
            assertNull(reports.last.first())
            reports.markSeen()
            assertNull(reports.last.first())
        }

    /** RNF-SEC-02: the keys that the app stores, in every form in which they could get into the logs. */
    @Test
    fun `the report has none of the known keys`() =
        runTest {
            val aes = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val store = KeystoreSecretStore.store(File(folder.root, "secrets.json"), backgroundScope, SilentLogger)
            val secrets = KeystoreSecretStore(store, SecretCipher { aes }, masker, backgroundScope.coroutineContext)
            val channel = ByteArray(32) { (it * 37 + 5).toByte() }
            secrets.write(SecretName("channel/pack"), Secret(channel))
            secrets.write(SecretName("map/key"), Secret("pk.tiles-9f8e7d"))
            val known =
                listOf(
                    channel.toHexString(),
                    channel.toHexString().uppercase(),
                    Base64.getEncoder().encodeToString(channel),
                    Base64.getUrlEncoder().withoutPadding().encodeToString(channel),
                    "pk.tiles-9f8e7d",
                )

            val log = eventLog()
            val logger = MaskingLogger(masker, log)
            known.forEach {
                logger.log(
                    LogLevel.WARN,
                    "leak $it",
                    "A key: $it",
                    IllegalStateException("At https://a.example/?k=$it"),
                )
            }
            Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
            val reports = crashes()
            reports.watch(onFailure = log::save)
            Thread
                .getDefaultUncaughtExceptionHandler()
                ?.uncaughtException(Thread.currentThread(), IllegalStateException(known.joinToString()))

            val nodes = InMemoryNodeRepository()
            val settings = InMemorySettingsRepository()
            val report =
                SupportReport(
                    SupportLogs(log, reports, InMemoryPacketLog()),
                    SupportRecords(nodes, InMemoryPositionRepository(nodes), settings),
                    FakeMeshGateway(),
                    PhoneInfo("1.0", "Phone", "14"),
                    masker,
                    clock,
                ).write(withPlaces = true)
            assertContains(report, "A key: ${SecretMasker.MASK}")
            assertContains(report, "IllegalStateException: ${SecretMasker.MASK}")
            val files = listOf(eventFile, crashFile).joinToString("") { it.readText() }
            known.forEach {
                assertFalse(it in report, "In the report: $it")
                assertFalse(it in files, "In the files: $it")
            }
        }

    private companion object {
        val SilentLogger = MaskingLogger(SecretMasker()) {}
    }
}
