package org.pawtrace.core.domain.retention

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class DataRetentionTest {
    private val clock = FakeClock(Samples.START)
    private val settings = InMemorySettingsRepository()
    private val outings = InMemoryOutingRepository()

    /** So many of each kind, in batches of two. */
    private val left = RecordKind.entries.associateWith { 3 }.toMutableMap()
    private val limits = mutableMapOf<RecordKind, Instant>()
    private var onDelete: suspend (RecordKind) -> Unit = {}
    private var failure: AppError? = null
    private val records =
        object : OldRecords {
            override suspend fun deleteSome(
                kind: RecordKind,
                before: Instant,
            ): AppResult<Int> {
                onDelete(kind)
                limits[kind] = before
                val some = minOf(2, left.getValue(kind))
                left[kind] = left.getValue(kind) - some
                return failure?.let { AppResult.Err(it) } ?: AppResult.Ok(some)
            }
        }
    private val retention = DataRetention(records, outings, settings, clock)
    private val outing = Outing(OutingId("walk"), "Walk", startedAt = Samples.START, subjects = emptySet())

    @Test
    fun `each kind of record lives as long as the settings say`() =
        runTest {
            settings.set(Defaults.RETENTION_TELEMETRY_DAYS, 7)
            assertEquals(AppResult.Ok(true), retention.run())
            assertEquals(setOf(0), left.values.toSet())
            val expected =
                mapOf(
                    RecordKind.POSITIONS to 30,
                    RecordKind.TELEMETRY to 7,
                    RecordKind.COMMANDS to 30,
                    RecordKind.ALERTS to 90,
                )
            assertEquals(expected.mapValues { Samples.START - it.value.days }, limits.toMap())
        }

    @Test
    fun `during an outing it waits`() =
        runTest {
            outings.start(outing)
            assertEquals(AppResult.Ok(false), retention.run())
            assertEquals(emptyMap(), limits.toMap())

            outings.finish(outing.id, Samples.START)
            assertEquals(AppResult.Ok(true), retention.run())
        }

    @Test
    fun `an outing that starts in the middle stops it`() =
        runTest {
            onDelete = { if (it == RecordKind.TELEMETRY) outings.start(outing) }
            assertEquals(AppResult.Ok(false), retention.run())
            assertEquals(mapOf(RecordKind.POSITIONS to 0, RecordKind.TELEMETRY to 1), left.toMap() - UNTOUCHED)
            assertEquals(setOf(3), UNTOUCHED.map { left.getValue(it) }.toSet())
        }

    @Test
    fun `a failure ends it`() =
        runTest {
            failure = AppError.Storage("delete old")
            assertEquals(AppResult.Err(AppError.Storage("delete old")), retention.run())
            assertEquals(setOf(RecordKind.POSITIONS), limits.keys.toSet())
        }

    private companion object {
        val UNTOUCHED = setOf(RecordKind.COMMANDS, RecordKind.ALERTS)
    }
}
