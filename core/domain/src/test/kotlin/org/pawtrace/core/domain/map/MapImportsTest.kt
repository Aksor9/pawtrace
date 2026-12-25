package org.pawtrace.core.domain.map

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeMapDownloader
import org.pawtrace.core.testing.fake.FakeMapFileImporter
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class MapImportsTest {
    private val regions = InMemoryMapRegionStore()
    private val downloader = FakeMapDownloader()
    private val importer = FakeMapFileImporter()
    private val clock = FakeClock()
    private val limits = MapLimits(InMemorySettingsRepository(), downloader)
    private val imported =
        ImportedMap("Pirineos", source.look, ordesa.bounds, 8..14, InstalledMap("/maps/1", 1_000, version = null))

    @Test
    fun `the map of a file is ready to use, and it is not of any source`() =
        runTest {
            importer.result = AppResult.Ok(imported)
            val imports = MapImports(regions, importer, limits, clock, this)
            imports.start("content://file")
            assertEquals<MapImport>(MapImport.Running(), imports.state.value)
            runCurrent()
            assertEquals<MapImport>(MapImport.None, imports.state.value)
            assertEquals(listOf("content://file"), importer.addresses)
            val region = regions.regions.first().single()
            assertEquals(RegionStatus.COMPLETED to MapSourceId.FILE, region.status to region.sourceId)
            assertEquals("Pirineos" to clock.now(), region.name to region.downloadedAt)
            assertEquals("/maps/1" to 1_000L, region.filePath to region.sizeBytes)
            assertEquals(8..14, region.minZoom..region.maxZoom)
        }

    @Test
    fun `it says why it failed until the user knows it`() =
        runTest {
            val imports = MapImports(regions, importer, limits, clock, this)
            importer.result = AppResult.Err(AppError.MapFileUnsupported)
            imports.start("content://photo")
            runCurrent()
            assertEquals<MapImport>(MapImport.Failed(AppError.MapFileUnsupported), imports.state.value)
            imports.clear()
            assertEquals<MapImport>(MapImport.None, imports.state.value)
        }

    @Test
    fun `a file that does not fit says which limit it is over`() =
        runTest {
            downloader.space = MapSpace(usedBytes = 0, freeBytes = 0)
            importer.result = AppResult.Err(AppError.MapAreaTooBig)
            val imports = MapImports(regions, importer, limits, clock, this)
            imports.start("content://big")
            runCurrent()
            assertEquals<MapImport>(MapImport.Failed(AppError.MapNoSpace), imports.state.value)
        }

    @Test
    fun `one at a time, and it can be stopped`() =
        runTest {
            val started = CompletableDeferred<(DownloadProgress?) -> Unit>()
            importer.work = {
                started.complete(it)
                awaitCancellation()
            }
            val imports = MapImports(regions, importer, limits, clock, this)
            imports.start("content://first")
            val report = started.await()
            report(DownloadProgress(1, 4))
            assertEquals<MapImport>(MapImport.Running(DownloadProgress(1, 4)), imports.state.value)
            imports.start("content://second")
            runCurrent()
            assertEquals(listOf("content://first"), importer.addresses)
            imports.clear()
            // What was already on its way changes nothing.
            report(DownloadProgress(2, 4))
            assertEquals<MapImport>(MapImport.None, imports.state.value)
            assertEquals(emptyList(), regions.regions.first())
        }
}
