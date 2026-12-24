package org.pawtrace.core.domain.map

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeMapDownloadQueue
import org.pawtrace.core.testing.fake.FakeMapDownloader
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days

@OptIn(ExperimentalCoroutinesApi::class)
class MapDownloadsTest {
    private val clock = FakeClock()
    private val regions = InMemoryMapRegionStore()
    private var catalogue = listOf(source)
    private val sources by lazy { InMemoryMapSourceRegistry(catalogue) }
    private val queue = FakeMapDownloadQueue()
    private val downloader = FakeMapDownloader()
    private val settings = InMemorySettingsRepository()
    private val download by lazy {
        RegionDownload(regions, sources, MapLimits(settings, downloader), downloader, clock)
    }
    private val downloads by lazy { MapDownloads(regions, queue, downloader, download) }
    private val updates by lazy { MapUpdates(regions, sources, downloader, settings, clock) }
    private val id = ordesa.id

    private suspend fun region(): OfflineRegion? = regions.find(id)

    private suspend fun status(): RegionStatus? = region()?.status

    /** Downloads something and stays there. */
    private fun waitForever(started: CompletableDeferred<Unit> = CompletableDeferred()) {
        downloader.downloads +=
            { report ->
                report(DownloadProgress(done = 1, total = 4))
                started.complete(Unit)
                awaitCancellation()
            }
    }

    @Test
    fun `a new region waits for its turn, and then it is complete`() =
        runTest {
            downloads.add(ordesa.copy(status = RegionStatus.COMPLETED)).ok()
            assertEquals(ordesa, region())
            assertEquals(mapOf(id to true), queue.waiting.toMap())

            val done = download.run(id)
            val expected =
                ordesa.copy(
                    status = RegionStatus.COMPLETED,
                    filePath = "1-v1.pmtiles",
                    sizeBytes = 1_000,
                    version = "v1",
                    downloadedAt = clock.now(),
                )
            assertEquals(expected, done)
            assertEquals(expected, region())
            assertEquals(
                listOf(MapRequest(ordesa.copy(status = RegionStatus.DOWNLOADING), source, 5_000_000)),
                downloader.requests,
            )
        }

    @Test
    fun `it says how much is done while it downloads`() =
        runTest {
            downloads.add(ordesa).ok()
            waitForever()
            assertNull(download.current.value)
            val work = launch { download.run(id) }
            runCurrent()
            val current = checkNotNull(download.current.value)
            assertEquals(id to 0.25f, current.region.id to current.progress?.fraction)
            work.cancelAndJoin()
            assertNull(download.current.value)
            assertEquals(0f, DownloadProgress(0, 0).fraction)
        }

    @Test
    fun `without network it waits, and goes on when it is back`() =
        runTest {
            downloads.add(ordesa).ok()
            waitForever()
            val work = launch { download.run(id) }
            runCurrent()
            assertEquals(RegionStatus.DOWNLOADING, status())
            work.cancelAndJoin()
            assertEquals(RegionStatus.PAUSED, status())
            assertEquals(true, region()?.isPending)
            assertEquals(RegionStatus.COMPLETED, download.run(id)?.status)
        }

    @Test
    fun `the user pauses and goes on`() =
        runTest {
            downloads.add(ordesa).ok()
            waitForever()
            val work = launch { download.run(id) }
            runCurrent()
            downloads.pause(id).ok()
            assertEquals(emptyMap(), queue.waiting.toMap())
            work.cancelAndJoin()
            assertEquals(true, region()?.isPausedByUser)
            assertEquals(emptyList(), downloader.discarded)

            // Something that was about to start does not.
            assertEquals(RegionStatus.PAUSED, download.run(id)?.status)

            downloads.resume(id).ok()
            assertEquals(mapOf(id to true), queue.waiting.toMap())
            assertEquals(RegionStatus.COMPLETED, download.run(id)?.status)
            downloads.resume(id).ok()
            assertEquals(RegionStatus.COMPLETED, status(), "There is nothing to resume")
        }

    @Test
    fun `it cancels only when nobody is writing`() =
        runTest {
            downloads.add(ordesa).ok()
            waitForever()
            val work = launch { download.run(id) }
            runCurrent()
            val order = launch { downloads.cancel(id).ok() }
            runCurrent()
            assertEquals(RegionStatus.CANCELLED, status())
            assertEquals(emptyList(), downloader.discarded)
            work.cancelAndJoin()
            order.join()
            assertEquals(listOf<Pair<RegionId, String?>>(id to null), downloader.discarded.toList())
            assertEquals(RegionStatus.CANCELLED, status())
        }

    @Test
    fun `a region that is cancelled while it ends is not completed`() =
        runTest {
            downloads.add(ordesa).ok()
            downloader.downloads += {
                regions.record(id, RegionEvent.Cancelled)
                AppResult.Ok(Unit)
            }
            assertEquals(RegionStatus.CANCELLED, download.run(id)?.status)
        }

    @Test
    fun `cancelling an update keeps the map`() =
        runTest {
            val old = ordesa.copy(status = RegionStatus.OUTDATED, filePath = "old")
            regions.save(old).ok()
            downloads.resume(id).ok()
            downloads.cancel(id).ok()
            assertEquals(old, region())
            assertEquals(listOf<Pair<RegionId, String?>>(id to "old"), downloader.discarded.toList())
        }

    @Test
    fun `deleting removes the region and everything of it`() =
        runTest {
            regions.save(ordesa.copy(status = RegionStatus.COMPLETED, filePath = "map")).ok()
            downloads.delete(id).ok()
            assertNull(region())
            assertEquals(listOf<Pair<RegionId, String?>>(id to null), downloader.discarded.toList())
            assertEquals(AppResult.Err(AppError.NotFound("region")), downloads.delete(id))
            assertNull(download.run(id))
        }

    @Test
    fun `an error of the network is tried again, and others are not`() =
        runTest {
            downloads.add(ordesa).ok()
            downloader.downloads += { AppResult.Err(AppError.MapDownloadInterrupted) }
            assertEquals(true, download.run(id)?.isPending)
            assertEquals(RegionStatus.RETRYABLE_ERROR, status())

            downloader.downloads += { AppResult.Err(AppError.MapAccessDenied) }
            assertEquals(false, download.run(id)?.isPending)
            assertEquals(AppError.MapAccessDenied, region()?.error)

            downloads.resume(id).ok()
            assertEquals(RegionStatus.COMPLETED, download.run(id)?.status)
        }

    @Test
    fun `a damaged map is downloaded again`() =
        runTest {
            downloads.add(ordesa).ok()
            downloader.installs += AppResult.Err(AppError.MapFileDamaged)
            assertEquals(true, download.run(id)?.isPending)
            assertEquals(RegionStatus.QUEUED, status())
            downloader.installs += AppResult.Err(AppError.MapFileDamaged)
            assertEquals(false, download.run(id)?.isPending)
            assertEquals(2, downloader.requests.size)
        }

    @Test
    fun `it never goes over a limit`() =
        runTest {
            downloads.add(ordesa).ok()
            downloader.space = MapSpace(usedBytes = 0, freeBytes = 1)
            assertEquals(AppError.MapNoSpace, download.run(id)?.error)
            assertEquals(emptyList(), downloader.requests, "It asks for nothing")

            // The size is only known when the download begins.
            downloader.space = MapSpace(usedBytes = 4_294_967_200, freeBytes = Long.MAX_VALUE / 2)
            downloader.downloads += { AppResult.Err(AppError.MapAreaTooBig) }
            downloads.resume(id).ok()
            assertEquals(AppError.MapStorageFull, download.run(id)?.error)
            assertEquals(96L, downloader.requests.single().maxBytes)
        }

    @Test
    fun `it respects what the source allows`() =
        runTest {
            regions.save(ordesa.copy(maxZoom = 16)).ok()
            assertEquals(AppError.MapAreaTooBig, download.run(id)?.error)
            regions.save(ordesa.copy(sourceId = MapSourceId("gone"))).ok()
            assertEquals(AppError.MapNotAvailable, download.run(id)?.error)
            assertEquals(emptyList(), downloader.requests)
        }

    @Test
    fun `without permission for offline use nothing is downloaded`() =
        runTest {
            catalogue = listOf(source.copy(policy = source.policy.copy(offlineAllowed = false)))
            downloads.add(ordesa).ok()
            assertEquals(AppError.MapAccessDenied, download.run(id)?.error)
            assertEquals(emptyList(), downloader.requests)
        }

    @Test
    fun `when the app starts, it goes on with what was pending`() =
        runTest {
            val all =
                RegionStatus.entries.map { ordesa.copy(id = RegionId(it.name), name = it.name, status = it) }
            all.forEach { regions.save(it).ok() }
            downloads.recover()
            assertEquals(all.toSet(), downloader.tidied?.toSet())
            assertEquals(
                listOf("DOWNLOADING", "QUEUED", "RETRYABLE_ERROR", "VERIFYING"),
                queue.waiting.keys
                    .map { it.value }
                    .sorted(),
            )
            assertEquals(setOf(false), queue.waiting.values.toSet(), "A long wait is not cut short")
            assertEquals(RegionStatus.PAUSED, regions.find(RegionId("DOWNLOADING"))?.status)
        }

    @Test
    fun `starting the app does not touch a download that has already begun`() =
        runTest {
            downloads.add(ordesa).ok()
            waitForever()
            val work = launch { download.run(id) }
            runCurrent()
            download.correct(id)
            assertEquals(RegionStatus.DOWNLOADING, status())
            work.cancelAndJoin()
        }

    @Test
    fun `an old map is outdated when its source has another one`() =
        runTest {
            downloads.add(ordesa).ok()
            download.run(id)
            downloader.version = AppResult.Ok("v2")
            clock.advanceBy(89.days)
            updates.find().ok()
            assertEquals(RegionStatus.COMPLETED, status(), "It is still recent")
            clock.advanceBy(1.days)
            downloader.version = AppResult.Ok("v1")
            updates.find().ok()
            assertEquals(RegionStatus.COMPLETED, status())

            downloader.version = AppResult.Err(AppError.MapDownloadInterrupted)
            assertEquals(AppResult.Err(AppError.MapDownloadInterrupted), updates.find())
            downloader.version = AppResult.Ok(null)
            updates.find().ok()
            assertEquals(RegionStatus.COMPLETED, status(), "Nobody knows")

            downloader.version = AppResult.Ok("v2")
            updates.find().ok()
            assertEquals(RegionStatus.OUTDATED, status())
            downloads.resume(id).ok()
            assertEquals("v2", download.run(id)?.version)
        }

    @Test
    fun `a map can have another name, but not an empty one`() =
        runTest {
            regions.save(ordesa).ok()
            downloads.rename(id, " Pineta ").ok()
            assertEquals("Pineta", region()?.name)
            assertEquals(AppResult.Err(AppError.InvalidInput("name")), downloads.rename(id, " "))
            assertEquals("Pineta", region()?.name)
        }

    @Test
    fun `the images of a file can be heights, but never a map with names`() =
        runTest {
            regions.save(ordesa.copy(look = ordesa.look.copy(kind = MapSourceKind.RASTER))).ok()
            downloads.changeKind(id, MapSourceKind.ELEVATION).ok()
            assertEquals(MapSourceKind.ELEVATION, region()?.look?.kind)
            downloads.changeKind(id, MapSourceKind.VECTOR).ok()
            assertEquals(MapSourceKind.ELEVATION, region()?.look?.kind)
        }
}
