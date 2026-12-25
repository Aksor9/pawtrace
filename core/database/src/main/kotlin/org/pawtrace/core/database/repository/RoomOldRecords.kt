package org.pawtrace.core.database.repository

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.domain.retention.OldRecords
import org.pawtrace.core.domain.retention.RecordKind
import kotlin.time.Instant

internal class RoomOldRecords(
    private val database: PawTraceDatabase,
    private val batch: Int = BATCH,
) : OldRecords {
    private val dao = database.retention()

    override suspend fun deleteSome(
        kind: RecordKind,
        before: Instant,
    ): AppResult<Int> =
        database.write("delete old") {
            val count =
                when (kind) {
                    RecordKind.POSITIONS -> dao.deletePositions(before, batch)
                    RecordKind.TELEMETRY -> dao.deleteTelemetry(before, batch)
                    RecordKind.COMMANDS -> dao.deleteCommands(before, batch)
                    RecordKind.ALERTS -> dao.deleteAlerts(before, batch)
                }
            AppResult.Ok(count)
        }

    private companion object {
        /** A position that arrives meanwhile has to wait for all of them. */
        const val BATCH = 500
    }
}
