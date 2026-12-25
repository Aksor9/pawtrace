package org.pawtrace.core.domain.retention

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.IntSetting
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Deletes each record when it gets as old as the settings say. What is in an outing stays with it. */
public class DataRetention(
    private val records: OldRecords,
    private val outings: OutingRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * Works for a while, so do not call it from a screen.
     *
     * @return whether it ended. During an outing it leaves the rest for another moment, because the phone has
     * more important things to write.
     */
    public suspend fun run(): AppResult<Boolean> {
        val ages = settings.settings.first()
        val now = clock.now()
        for ((kind, age) in AGES) {
            val result = delete(kind, now - ages[age].days)
            if (result != ENDED) return result
        }
        return ENDED
    }

    private suspend fun delete(
        kind: RecordKind,
        before: Instant,
    ): AppResult<Boolean> {
        // Until it looks, there can be some.
        var last: AppResult<Int> = AppResult.Ok(1)
        while (last is AppResult.Ok && last.value > 0 && outings.active.first() == null) {
            last = records.deleteSome(kind, before)
        }
        return last.map { it == 0 }
    }

    private companion object {
        val ENDED = AppResult.Ok(true)
        val AGES: Map<RecordKind, IntSetting> =
            mapOf(
                RecordKind.POSITIONS to Defaults.RETENTION_POSITIONS_OUTSIDE_OUTINGS_DAYS,
                RecordKind.TELEMETRY to Defaults.RETENTION_TELEMETRY_DAYS,
                RecordKind.COMMANDS to Defaults.RETENTION_COMMAND_LOG_DAYS,
                RecordKind.ALERTS to Defaults.RETENTION_ALERTS_DAYS,
            )
    }
}
