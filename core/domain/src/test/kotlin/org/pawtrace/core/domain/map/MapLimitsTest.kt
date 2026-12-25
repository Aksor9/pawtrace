package org.pawtrace.core.domain.map

import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.testing.fake.FakeMapDownloader
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals

/** SDD §12.5. */
class MapLimitsTest {
    private val settings = InMemorySettingsRepository()
    private val downloader = FakeMapDownloader()
    private val limits = MapLimits(settings, downloader)
    private val mb = 1L shl 20
    private val big = source.copy(policy = source.policy.copy(maxBytesPerRegion = Long.MAX_VALUE))

    @Test
    fun `the lowest limit counts`() =
        runTest {
            assertEquals(MapLimit(5_000_000, AppError.MapAreaTooBig), limits.of(source, null))

            downloader.space = MapSpace(usedBytes = 4_000 * mb, freeBytes = 10_000 * mb)
            assertEquals(MapLimit(96 * mb, AppError.MapStorageFull), limits.of(big, null))

            downloader.space = MapSpace(usedBytes = 4_000 * mb, freeBytes = 550 * mb)
            assertEquals(MapLimit(50 * mb, AppError.MapNoSpace), limits.of(big, null))

            settings.set(Defaults.MAPS_FREE_SPACE_MARGIN_MB, 100)
            settings.set(Defaults.MAPS_MAX_STORAGE_MB, 4_300)
            assertEquals(MapLimit(300 * mb, AppError.MapStorageFull), limits.of(big, null))
        }

    @Test
    fun `without room there is none, instead of a negative one`() =
        runTest {
            downloader.space = MapSpace(usedBytes = 5_000 * mb, freeBytes = 10_000 * mb)
            assertEquals(MapLimit(0, AppError.MapStorageFull), limits.of(big, null))
            downloader.space = MapSpace(usedBytes = 0, freeBytes = 200 * mb)
            assertEquals(MapLimit(0, AppError.MapNoSpace), limits.of(big, null))
        }

    @Test
    fun `what the region already has is not counted twice`() =
        runTest {
            downloader.space = MapSpace(usedBytes = 4_096 * mb, freeBytes = 600 * mb)
            downloader.bytes[ordesa.id] = RegionBytes(installed = 100 * mb, unfinished = 50 * mb)
            assertEquals(MapLimit(150 * mb, AppError.MapStorageFull), limits.of(big, ordesa.id).copy())

            // The old map takes its place in the phone until the new one is complete.
            downloader.space = MapSpace(usedBytes = 1_000 * mb, freeBytes = 600 * mb)
            assertEquals(MapLimit(150 * mb, AppError.MapNoSpace), limits.of(big, ordesa.id))
        }
}
