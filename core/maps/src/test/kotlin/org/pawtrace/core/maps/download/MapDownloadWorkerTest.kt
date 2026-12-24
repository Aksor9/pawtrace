package org.pawtrace.core.maps.download

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.CurrentDownload
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.MapDownloadNotices
import org.pawtrace.core.domain.map.MapDownloads
import org.pawtrace.core.domain.map.MapLimits
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSpace
import org.pawtrace.core.domain.map.MapUpdates
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.maps.catalogue.MapCatalogue
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.model.RegionStatus.CANCELLED
import org.pawtrace.core.model.RegionStatus.COMPLETED
import org.pawtrace.core.model.RegionStatus.DOWNLOADING
import org.pawtrace.core.model.RegionStatus.FATAL_ERROR
import org.pawtrace.core.model.RegionStatus.OUTDATED
import org.pawtrace.core.model.RegionStatus.PAUSED
import org.pawtrace.core.model.RegionStatus.QUEUED
import org.pawtrace.core.model.RegionStatus.RETRYABLE_ERROR
import org.pawtrace.core.model.RegionStatus.VERIFYING
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeMapDownloader
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Each arrow of SDD §11.5, with the real WorkManager. */
@RunWith(AndroidJUnit4::class)
class MapDownloadWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source =
        checkNotNull(MapCatalogue.parse(File("../../catalog/map-sources.json").readText())).sources.first()
    private val region =
        OfflineRegion(
            id = RegionId("1"),
            sourceId = source.id,
            look = source.look,
            name = "Ordesa",
            bounds = BoundingBox(LatLonE7.ofDegrees(42.5, -0.2), LatLonE7.ofDegrees(42.8, 0.2)),
            minZoom = 0,
            maxZoom = 14,
            status = QUEUED,
        )

    /** Remembers the states of the region, one after another, before anyone can see them. */
    private class Diary(
        private val store: InMemoryMapRegionStore = InMemoryMapRegionStore(),
    ) : MapRegionStore by store {
        val states = CopyOnWriteArrayList<RegionStatus>()

        override suspend fun save(region: OfflineRegion): AppResult<Unit> {
            states += region.status
            return store.save(region)
        }

        override suspend fun update(
            id: RegionId,
            change: (OfflineRegion) -> OfflineRegion?,
        ): AppResult<OfflineRegion?> = store.update(id) { region -> change(region)?.also { states += it.status } }
    }

    private class Notices : MapDownloadNotices {
        val said = CopyOnWriteArrayList<String>()

        override fun downloading(current: CurrentDownload) {
            said += "downloading ${current.region.name}"
        }

        override fun stopped() {
            said += "stopped"
        }

        override fun ended(region: OfflineRegion) {
            said += "ended ${region.status}"
        }
    }

    private val clock = FakeClock()
    private val regions = Diary()
    private val sources = InMemoryMapSourceRegistry(listOf(source))
    private val downloader = FakeMapDownloader()
    private val settings = InMemorySettingsRepository()
    private val notices = Notices()
    private val download = RegionDownload(regions, sources, MapLimits(settings, downloader), downloader, clock)
    private val downloads = MapDownloads(regions, WorkManagerDownloadQueue(context), downloader, download)

    @Before
    fun setUp() {
        val configuration =
            Configuration
                .Builder()
                .setWorkerFactory(MapDownloadWorker.Factory({ download }, { notices }))
                .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, configuration)
    }

    private val works by lazy {
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WorkManagerDownloadQueue.nameOf(region.id))
    }

    private suspend fun work(): WorkInfo? = works.first().singleOrNull()

    private fun driver() = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context))

    /** There is network and space, and no more waiting. */
    private suspend fun go() {
        // After an attempt, WorkManager takes a moment to put it in the queue again.
        val waiting = works.mapNotNull { it.singleOrNull() }.first { it.state == WorkInfo.State.ENQUEUED }
        do {
            // The driver forgets it if the work is not in its own queue yet.
            driver().setAllConstraintsMet(waiting.id)
            delay(5.milliseconds)
            val now = work()
        } while (now?.state == WorkInfo.State.ENQUEUED && now.runAttemptCount == waiting.runAttemptCount)
    }

    private suspend fun reach(status: RegionStatus) {
        regions.regions.first { all -> all.single().status == status }
    }

    private suspend fun until(condition: () -> Boolean) {
        while (!condition()) delay(5.milliseconds)
    }

    /** Begins a download that does not end. */
    private suspend fun goAndStay() {
        downloader.downloads +=
            { report ->
                report(DownloadProgress(1, 4))
                awaitCancellation()
            }
        go()
        // Its state changes a bit before.
        until { download.current.value?.progress != null }
        assertEquals(DOWNLOADING, regions.states.last())
    }

    private fun test(block: suspend () -> Unit) =
        runBlocking {
            checkNotNull(withTimeoutOrNull(5.seconds) { block() }) { "It stays in ${regions.states}, with ${work()}" }
        }

    @Test
    fun `it waits for network and space, downloads, checks and ends`() =
        test {
            downloads.add(region).value()
            val constraints = checkNotNull(work()).constraints
            assertEquals(NetworkType.CONNECTED, constraints.requiredNetworkType)
            assertEquals(true, constraints.requiresStorageNotLow())
            assertEquals(listOf(QUEUED), regions.states.toList())
            go()
            reach(COMPLETED)
            assertEquals(listOf(QUEUED, DOWNLOADING, VERIFYING, COMPLETED), regions.states.toList())
        }

    @Test
    fun `without network it pauses, and goes on when it is back`() =
        test {
            downloads.add(region).value()
            goAndStay()
            val running = checkNotNull(work()).id
            driver().stopRunningWorkWithReason(running, WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY)
            reach(PAUSED)
            go()
            reach(COMPLETED)
            assertEquals(
                listOf(QUEUED, DOWNLOADING, PAUSED, DOWNLOADING, VERIFYING, COMPLETED),
                regions.states.toList(),
            )
        }

    @Test
    fun `the user pauses it and it does not go on alone`() =
        test {
            downloads.add(region).value()
            goAndStay()
            downloads.pause(region.id).value()
            assertEquals(WorkInfo.State.CANCELLED, work()?.state)
            downloads.resume(region.id).value()
            go()
            reach(COMPLETED)
            assertEquals(
                listOf(QUEUED, DOWNLOADING, PAUSED, QUEUED, DOWNLOADING, VERIFYING, COMPLETED),
                regions.states.toList(),
            )
        }

    @Test
    fun `a damaged map goes back to the queue`() =
        test {
            downloader.installs += AppResult.Err(AppError.MapFileDamaged)
            downloads.add(region).value()
            go()
            until { regions.states.size == 4 }
            go()
            reach(COMPLETED)
            assertEquals(
                listOf(QUEUED, DOWNLOADING, VERIFYING, QUEUED, DOWNLOADING, VERIFYING, COMPLETED),
                regions.states.toList(),
            )
        }

    @Test
    fun `after an error of the network it tries again later`() =
        test {
            downloader.downloads += { AppResult.Err(AppError.MapDownloadInterrupted) }
            downloads.add(region).value()
            go()
            reach(RETRYABLE_ERROR)
            go()
            reach(COMPLETED)
            assertEquals(2, downloader.requests.size)
            assertEquals(
                listOf(QUEUED, DOWNLOADING, RETRYABLE_ERROR, DOWNLOADING, VERIFYING, COMPLETED),
                regions.states.toList(),
            )
        }

    @Test
    fun `without space it does not try again`() =
        test {
            downloader.space = MapSpace(usedBytes = 0, freeBytes = 1)
            downloads.add(region).value()
            go()
            reach(FATAL_ERROR)
            works.first { it.single().state == WorkInfo.State.SUCCEEDED }
            assertEquals(listOf(QUEUED, DOWNLOADING, FATAL_ERROR), regions.states.toList())
            assertEquals("ended FATAL_ERROR", notices.said.last())
        }

    @Test
    fun `it can be cancelled before it starts and while it downloads`() =
        test {
            downloads.add(region).value()
            downloads.cancel(region.id).value()
            assertEquals(WorkInfo.State.CANCELLED, work()?.state)

            downloads.resume(region.id).value()
            goAndStay()
            downloads.cancel(region.id).value()
            assertEquals(listOf(QUEUED, CANCELLED, QUEUED, DOWNLOADING, CANCELLED), regions.states.toList())
        }

    @Test
    fun `an outdated map is updated when the user wants`() =
        test {
            downloads.add(region).value()
            go()
            reach(COMPLETED)
            clock.advanceBy(100.days)
            downloader.version = AppResult.Ok("v2")
            MapUpdates(regions, sources, downloader, settings, clock).find().value()
            downloads.resume(region.id).value()
            go()
            regions.regions.first { it.single().version == "v2" }
            assertEquals(
                listOf(COMPLETED, OUTDATED, QUEUED, DOWNLOADING, VERIFYING, COMPLETED),
                regions.states.drop(3),
            )
        }

    @Test
    fun `the app starts from time to time until the download ends`() =
        test {
            val all = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(MapDownloadWatch.NAME)

            suspend fun watch() = TestListenableWorkerBuilder<MapDownloadWatch>(context).build().doWork()
            downloads.add(region).value()
            assertEquals(Result.success(), watch())
            val waiting = all.first().single()
            assertEquals(WorkInfo.State.ENQUEUED, waiting.state)
            assertEquals(15.minutes, waiting.periodicityInfo?.repeatIntervalMillis?.milliseconds)
            assertEquals(NetworkType.CONNECTED, waiting.constraints.requiredNetworkType)
            go()
            works.first { it.single().state == WorkInfo.State.SUCCEEDED }
            assertEquals(Result.success(), watch())
            all.first { it.single().state == WorkInfo.State.CANCELLED }
        }

    @Test
    fun `it says what it does`() =
        test {
            downloads.add(region).value()
            goAndStay()
            until { notices.said.isNotEmpty() }
            assertEquals(listOf("downloading Ordesa"), notices.said.toList())
            downloads.pause(region.id).value()
            until { notices.said.size > 1 }
            assertEquals("stopped", notices.said.last())
        }

    @Test
    fun `without a region there is nothing to do`() =
        test {
            val worker =
                TestListenableWorkerBuilder<MapDownloadWorker>(context)
                    .setWorkerFactory(MapDownloadWorker.Factory({ download }, { notices }))
                    .build()
            assertEquals(Result.failure(), worker.doWork())
            assertEquals(emptyList(), notices.said.toList())
        }
}
