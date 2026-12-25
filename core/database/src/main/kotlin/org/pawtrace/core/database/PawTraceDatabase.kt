package org.pawtrace.core.database

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.DeleteColumn
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import org.pawtrace.core.database.dao.ActivityDao
import org.pawtrace.core.database.dao.AlertDao
import org.pawtrace.core.database.dao.ArchiveDao
import org.pawtrace.core.database.dao.CollarCopyDao
import org.pawtrace.core.database.dao.CollarDao
import org.pawtrace.core.database.dao.CommandDao
import org.pawtrace.core.database.dao.GatewayDao
import org.pawtrace.core.database.dao.GroupDao
import org.pawtrace.core.database.dao.IntervalStateDao
import org.pawtrace.core.database.dao.NodeAssignmentDao
import org.pawtrace.core.database.dao.NodeDao
import org.pawtrace.core.database.dao.OfflineRegionDao
import org.pawtrace.core.database.dao.OutingDao
import org.pawtrace.core.database.dao.OutingGapDao
import org.pawtrace.core.database.dao.PacketLogDao
import org.pawtrace.core.database.dao.PlaceDao
import org.pawtrace.core.database.dao.PositionDao
import org.pawtrace.core.database.dao.RetentionDao
import org.pawtrace.core.database.dao.SpeciesDao
import org.pawtrace.core.database.dao.SubjectDao
import org.pawtrace.core.database.dao.TelemetryDao
import org.pawtrace.core.database.dao.TrackDao
import org.pawtrace.core.database.dao.UserTrackDao
import org.pawtrace.core.database.entity.ActivityStatsEntity
import org.pawtrace.core.database.entity.AlertEventEntity
import org.pawtrace.core.database.entity.AlertRuleEntity
import org.pawtrace.core.database.entity.CollarAdministratorsEntity
import org.pawtrace.core.database.entity.CollarBluetoothEntity
import org.pawtrace.core.database.entity.CollarCopyEntity
import org.pawtrace.core.database.entity.CommandEntity
import org.pawtrace.core.database.entity.GatewayEntity
import org.pawtrace.core.database.entity.GeofenceEntity
import org.pawtrace.core.database.entity.GroupEntity
import org.pawtrace.core.database.entity.GroupMemberEntity
import org.pawtrace.core.database.entity.IntervalStateEntity
import org.pawtrace.core.database.entity.NodeAssignmentEntity
import org.pawtrace.core.database.entity.NodeEntity
import org.pawtrace.core.database.entity.OfflineRegionEntity
import org.pawtrace.core.database.entity.OutingEntity
import org.pawtrace.core.database.entity.OutingGapEntity
import org.pawtrace.core.database.entity.OutingSubjectEntity
import org.pawtrace.core.database.entity.OwnedCollarEntity
import org.pawtrace.core.database.entity.PacketLogEntity
import org.pawtrace.core.database.entity.PositionFixEntity
import org.pawtrace.core.database.entity.SpeciesEntity
import org.pawtrace.core.database.entity.SubjectEntity
import org.pawtrace.core.database.entity.TelemetryEntity
import org.pawtrace.core.database.entity.UserMarkerEntity
import org.pawtrace.core.database.entity.UserTrackPointEntity
import kotlin.time.Instant

/**
 * The source of truth of the app (ADR-004). Secrets are never stored here.
 *
 * Every change of the schema needs a new version and a tested migration (SDD §10.5).
 */
@Database(
    entities = [
        SpeciesEntity::class,
        SubjectEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class,
        NodeEntity::class,
        NodeAssignmentEntity::class,
        PositionFixEntity::class,
        TelemetryEntity::class,
        OutingEntity::class,
        OutingSubjectEntity::class,
        OutingGapEntity::class,
        UserTrackPointEntity::class,
        ActivityStatsEntity::class,
        AlertRuleEntity::class,
        AlertEventEntity::class,
        OfflineRegionEntity::class,
        GatewayEntity::class,
        GeofenceEntity::class,
        UserMarkerEntity::class,
        CommandEntity::class,
        IntervalStateEntity::class,
        OwnedCollarEntity::class,
        CollarAdministratorsEntity::class,
        CollarBluetoothEntity::class,
        CollarCopyEntity::class,
        PacketLogEntity::class,
    ],
    version = 11,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6, spec = KnowsWhatItWrote::class),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8, spec = ComputesTheFarthest::class),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
    ],
)
@ColumnTypeConverters(InstantConverter::class)
@Suppress("TooManyFunctions") // One for each DAO.
internal abstract class PawTraceDatabase : RoomDatabase() {
    abstract fun subjects(): SubjectDao

    abstract fun species(): SpeciesDao

    abstract fun groups(): GroupDao

    abstract fun nodes(): NodeDao

    abstract fun collars(): CollarDao

    abstract fun collarCopies(): CollarCopyDao

    abstract fun nodeAssignments(): NodeAssignmentDao

    abstract fun positions(): PositionDao

    abstract fun tracks(): TrackDao

    abstract fun telemetry(): TelemetryDao

    abstract fun outings(): OutingDao

    abstract fun outingGaps(): OutingGapDao

    abstract fun userTracks(): UserTrackDao

    abstract fun activities(): ActivityDao

    abstract fun archive(): ArchiveDao

    abstract fun alerts(): AlertDao

    abstract fun regions(): OfflineRegionDao

    abstract fun gateways(): GatewayDao

    abstract fun places(): PlaceDao

    abstract fun commands(): CommandDao

    abstract fun intervalStates(): IntervalStateDao

    abstract fun packetLog(): PacketLogDao

    abstract fun retention(): RetentionDao
}

/**
 * Until version 6 the app did not store what it had written in a collar. If it knew how the collar was before, it
 * had written what it wanted from it, or was about to.
 */
internal class KnowsWhatItWrote : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL(
            "UPDATE tracker_interval_state SET written = requestedPositionSecs || '/' || requestedGpsSecs " +
                "WHERE originalPositionSecs IS NOT NULL",
        )
    }
}

/** Until version 8 the app wrote down how far each animal got from the user. Now it knows where the user was. */
@DeleteColumn(tableName = "outing_subject", columnName = "farthestM")
internal class ComputesTheFarthest : AutoMigrationSpec

/** Instants as milliseconds since 1970, in UTC. */
internal class InstantConverter {
    @ColumnTypeConverter
    fun toMilliseconds(instant: Instant?): Long? = instant?.toEpochMilliseconds()

    @ColumnTypeConverter
    fun fromMilliseconds(milliseconds: Long?): Instant? = milliseconds?.let(Instant::fromEpochMilliseconds)
}
