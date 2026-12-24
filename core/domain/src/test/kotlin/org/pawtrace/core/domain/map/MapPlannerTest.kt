package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.megabytes
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeMapDownloadQueue
import org.pawtrace.core.testing.fake.FakeMapDownloader
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals

class MapPlannerTest {
    private val downloader = FakeMapDownloader()
    private val settings = InMemorySettingsRepository()
    private val limits = MapLimits(settings, downloader)
    private val planner = MapPlanner(limits, downloader)
    private val area = ordesa.bounds
    private val base = source.copy(policy = source.policy.copy(maxBytesPerRegion = 3_000.megabytes))
    private val relief =
        base.copy(
            id = MapSourceId("relief"),
            kind = MapSourceKind.ELEVATION,
            policy = base.policy.copy(maxZoomOffline = 12),
        )

    /** Each level of detail takes the double. */
    private fun sizes(bytesAtZero: Long) =
        { query: MapQuery ->
            val all = (0..query.maxZoom).associateWith { bytesAtZero shl it }
            AppResult.Ok(MapSizes(all.filterValues { it <= query.maxBytes }, isExact = true))
        }

    private suspend fun plan(
        maxZoom: Int,
        vararg sources: MapSource = arrayOf(base, relief),
    ): MapPlan = planner.estimate(area, sources.toList()).ok().at(maxZoom)

    @Test
    fun `the maps of an area add up, each one with the detail that its source allows`() =
        runTest {
            downloader.estimate = sizes(1_000)
            val plan = plan(maxZoom = 14)
            assertEquals(listOf(MapPart(base, 14), MapPart(relief, 12)), plan.parts)
            assertEquals((1_000L shl 14) + (1_000L shl 12), plan.bytes)
            assertEquals(14 to null, plan.bestZoom to plan.problem)
            assertEquals(true, plan.isExact)
        }

    @Test
    fun `if a map is over the limit of its source, it says how much detail fits`() =
        runTest {
            downloader.estimate = sizes(1.megabytes)
            // 2048 MB fit, and 4096 MB do not.
            val plan = plan(maxZoom = 12, base)
            assertEquals(null, plan.bytes)
            assertEquals(AppError.MapAreaTooBig, plan.problem)
            assertEquals(11, plan.bestZoom)
            assertEquals(2_048.megabytes, plan(maxZoom = 11, base).bytes)
        }

    @Test
    fun `maps that fit one by one can be too much together`() =
        runTest {
            downloader.estimate = sizes(1.megabytes)
            // Each one takes 2048 MB, and the user allows 4095 MB.
            settings.set(Defaults.MAPS_MAX_STORAGE_MB, 4_095)
            val plan = plan(maxZoom = 11)
            assertEquals(null to AppError.MapStorageFull, plan.bytes to plan.problem)
            assertEquals(10, plan.bestZoom)
        }

    @Test
    fun `without space in the phone nothing fits`() =
        runTest {
            downloader.estimate = sizes(1.megabytes)
            downloader.space = MapSpace(usedBytes = 0, freeBytes = 500.megabytes)
            val plan = plan(maxZoom = 11)
            assertEquals(null to AppError.MapNoSpace, plan.bytes to plan.problem)
            assertEquals(null, plan.bestZoom)
        }

    @Test
    fun `one estimate makes the total an estimate, and one error is the answer`() =
        runTest {
            downloader.estimate = { AppResult.Ok(MapSizes(mapOf(it.maxZoom to 10L), isExact = it.source == base)) }
            assertEquals(false, plan(maxZoom = 14).isExact)
            val failure = AppResult.Err(AppError.MapDownloadInterrupted)
            downloader.estimate = { if (it.source == base) sizes(1)(it) else failure }
            assertEquals(failure, planner.estimate(area, listOf(base, relief)))
        }

    @Test
    fun `it is measured only once, and not beyond what the user can want`() =
        runTest {
            val asked = ArrayList<Pair<MapSource, Int>>()
            downloader.estimate = { query -> sizes(1_000)(query).also { asked += query.source to query.maxZoom } }
            val estimate = planner.estimate(area, listOf(base, relief), maxZoom = 13).ok()
            assertEquals(4_000, estimate.at(1).bytes)
            assertEquals((1_000L shl 13) + (1_000L shl 12), estimate.at(13).bytes)
            assertEquals(13 to estimate.at(13).bytes, estimate.at(Int.MAX_VALUE).run { bestZoom to bytes })
            assertEquals(setOf(base to 13, relief to 12), asked.toSet())
            assertEquals(2, asked.size)
        }

    @Test
    fun `all the maps of a plan are downloaded with the same name`() =
        runTest {
            val regions = InMemoryMapRegionStore()
            val queue = FakeMapDownloadQueue()
            val download =
                RegionDownload(regions, InMemoryMapSourceRegistry(listOf(base)), limits, downloader, FakeClock())
            MapDownloads(regions, queue, downloader, download).add(plan(maxZoom = 14), " Aneto ").ok()
            val stored = regions.regions.first()
            assertEquals(setOf(base.look to 14, relief.look to 12), stored.map { it.look to it.maxZoom }.toSet())
            assertEquals(List(2) { "Aneto" to area }, stored.map { it.name to it.bounds })
            assertEquals(List(2) { RegionStatus.QUEUED }, stored.map { it.status })
            assertEquals(stored.map { it.id }.toSet(), queue.waiting.keys)
        }
}
