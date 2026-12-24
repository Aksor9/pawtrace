package org.pawtrace.core.domain.map

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppError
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** The table of SDD §11.5. */
class RegionEventTest {
    private val map = InstalledMap("/maps/1", 1_000, "v2")
    private val now = Instant.parse("2026-03-02T10:00:00Z")

    /** For a new region without errors. What is not here can not happen. */
    private val table: Map<RegionEvent, Map<RegionStatus, RegionStatus>> =
        mapOf(
            RegionEvent.Requested to
                listOf(PAUSED, RETRYABLE_ERROR, FATAL_ERROR, CANCELLED, OUTDATED).associateWith { QUEUED },
            RegionEvent.Unblocked to listOf(RETRYABLE_ERROR, DOWNLOADING, VERIFYING).associateWith { QUEUED },
            RegionEvent.Started to mapOf(QUEUED to DOWNLOADING),
            RegionEvent.PausedByUser to listOf(QUEUED, DOWNLOADING, RETRYABLE_ERROR, PAUSED).associateWith { PAUSED },
            RegionEvent.Interrupted to listOf(DOWNLOADING, VERIFYING).associateWith { PAUSED },
            RegionEvent.Received to mapOf(DOWNLOADING to VERIFYING),
            RegionEvent.Installed(map, now) to mapOf(VERIFYING to COMPLETED),
            RegionEvent.Failed(AppError.MapDownloadInterrupted) to
                listOf(DOWNLOADING, VERIFYING).associateWith { RETRYABLE_ERROR },
            RegionEvent.Failed(AppError.MapFileDamaged) to listOf(DOWNLOADING, VERIFYING).associateWith { QUEUED },
            RegionEvent.Failed(AppError.MapNoSpace) to listOf(DOWNLOADING, VERIFYING).associateWith { FATAL_ERROR },
            RegionEvent.Superseded to mapOf(COMPLETED to OUTDATED),
            RegionEvent.Cancelled to
                listOf(
                    QUEUED,
                    DOWNLOADING,
                    PAUSED,
                    VERIFYING,
                    RETRYABLE_ERROR,
                    FATAL_ERROR,
                ).associateWith { CANCELLED },
        )

    @TestFactory
    fun `each event only happens where the design says`(): List<DynamicTest> =
        table.flatMap { (event, changes) ->
            RegionStatus.entries.map { from ->
                DynamicTest.dynamicTest("$event in $from") {
                    assertEquals(changes[from], event.on(ordesa.copy(status = from))?.status)
                }
            }
        }

    @Test
    fun `without network it goes on alone, and after a pause of the user it does not`() {
        val downloading = ordesa.copy(status = DOWNLOADING)
        val withoutNetwork = checkNotNull(RegionEvent.Interrupted.on(downloading))
        assertEquals(AppError.MapDownloadInterrupted, withoutNetwork.error)
        assertEquals(QUEUED, RegionEvent.Unblocked.on(withoutNetwork)?.status)
        val byUser = checkNotNull(RegionEvent.PausedByUser.on(withoutNetwork))
        assertNull(RegionEvent.Unblocked.on(byUser))
        assertEquals(listOf(true, false), listOf(withoutNetwork, byUser).map { it.isPending })
    }

    @Test
    fun `a map that arrives damaged twice in a row is not asked for again`() {
        val damaged = RegionEvent.Failed(AppError.MapFileDamaged)
        val once = checkNotNull(damaged.on(ordesa.copy(status = VERIFYING)))
        assertEquals(QUEUED, once.status)
        val twice = damaged.on(checkNotNull(RegionEvent.Started.on(once)))
        assertEquals(FATAL_ERROR, twice?.status)
        assertEquals(AppError.MapFileDamaged, twice?.error)
        // If the user insists, it starts from zero.
        assertNull(RegionEvent.Requested.on(checkNotNull(twice))?.error)
    }

    @Test
    fun `a new version replaces the map only at the end`() {
        val old = ordesa.copy(status = OUTDATED, filePath = "/maps/old", version = "v1", sizeBytes = 900)
        val updating = checkNotNull(RegionEvent.Started.on(checkNotNull(RegionEvent.Requested.on(old))))
        assertEquals("/maps/old", updating.filePath)
        assertEquals(old, RegionEvent.Cancelled.on(updating), "The one that it had stays")
        assertEquals(
            old.copy(status = COMPLETED, filePath = "/maps/1", sizeBytes = 1_000, version = "v2", downloadedAt = now),
            RegionEvent.Installed(map, now).on(updating.copy(status = VERIFYING)),
        )
    }

    @Test
    fun `an error is known by its code`() {
        assertNull(ordesa.error)
        assertEquals(AppError.MapNoSpace, ordesa.copy(errorCode = "MAP-010").error)
        assertEquals(AppError.Storage("map"), ordesa.copy(errorCode = "STO-001").error)
    }
}
