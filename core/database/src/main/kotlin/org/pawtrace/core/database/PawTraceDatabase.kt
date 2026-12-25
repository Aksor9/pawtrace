package org.pawtrace.core.database

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import org.pawtrace.core.database.dao.AlertDao
import org.pawtrace.core.database.dao.ArchiveDao
import org.pawtrace.core.database.dao.CommandDao
import org.pawtrace.core.database.dao.GatewayDao
import org.pawtrace.core.database.dao.GroupDao
import org.pawtrace.core.database.dao.IntervalStateDao
import org.pawtrace.core.database.dao.NodeAssignmentDao
import org.pawtrace.core.database.dao.NodeDao
import org.pawtrace.core.database.dao.OfflineRegionDao
import org.pawtrace.core.database.dao.OutingDao
import org.pawtrace.core.database.dao.OutingGapDao
import org.pawtrace.core.database.dao.PlaceDao
import org.pawtrace.core.database.dao.PositionDao
import org.pawtrace.core.database.dao.SpeciesDao
import org.pawtrace.core.database.dao.SubjectDao
import org.pawtrace.core.database.dao.TelemetryDao
import org.pawtrace.core.database.dao.TrackDao
import org.pawtrace.core.database.entity.AlertEventEntity
import org.pawtrace.core.database.entity.AlertRuleEntity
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
import org.pawtrace.core.database.entity.PositionFixEntity
import org.pawtrace.core.database.entity.SpeciesEntity
import org.pawtrace.core.database.entity.SubjectEntity
import org.pawtrace.core.database.entity.TelemetryEntity
import org.pawtrace.core.database.entity.UserMarkerEntity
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
        AlertRuleEntity::class,
        AlertEventEntity::class,
        OfflineRegionEntity::class,
        GatewayEntity::class,
        GeofenceEntity::class,
        UserMarkerEntity::class,
        CommandEntity::class,
        IntervalStateEntity::class,
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
@ColumnTypeConverters(InstantConverter::class)
@Suppress("TooManyFunctions") // One for each DAO.
internal abstract class PawTraceDatabase : RoomDatabase() {
    abstract fun subjects(): SubjectDao

    abstract fun species(): SpeciesDao

    abstract fun groups(): GroupDao

    abstract fun nodes(): NodeDao

    abstract fun nodeAssignments(): NodeAssignmentDao

    abstract fun positions(): PositionDao

    abstract fun tracks(): TrackDao

    abstract fun telemetry(): TelemetryDao

    abstract fun outings(): OutingDao

    abstract fun outingGaps(): OutingGapDao

    abstract fun archive(): ArchiveDao

    abstract fun alerts(): AlertDao

    abstract fun regions(): OfflineRegionDao

    abstract fun gateways(): GatewayDao

    abstract fun places(): PlaceDao

    abstract fun commands(): CommandDao

    abstract fun intervalStates(): IntervalStateDao
}

/** Instants as milliseconds since 1970, in UTC. */
internal class InstantConverter {
    @ColumnTypeConverter
    fun toMilliseconds(instant: Instant?): Long? = instant?.toEpochMilliseconds()

    @ColumnTypeConverter
    fun fromMilliseconds(milliseconds: Long?): Instant? = milliseconds?.let(Instant::fromEpochMilliseconds)
}
