package org.pawtrace.core.database.entity

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.Climb
import org.pawtrace.core.domain.activity.DataQuality
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.milliseconds

/** What somebody did in a finished outing. Every outing with an activity has one for the user. */
@Entity(
    tableName = "activity_stats",
    foreignKeys = [
        ForeignKey(
            entity = OutingEntity::class,
            parentColumns = ["id"],
            childColumns = ["outingId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("outingId", "subjectId"), Index("subjectId")],
)
internal data class ActivityStatsEntity(
    val outingId: String,
    /** `null` for the user. */
    val subjectId: String?,
    val algorithmVersion: Int,
    val distanceM: Double,
    val durationMs: Long,
    val movingTimeMs: Long,
    val movingSpeedKmh: Double?,
    val maxSpeedKmh: Double?,
    @Embedded val climb: StoredClimb?,
    val farthestM: Double?,
    val fixCount: Int,
    val medianIntervalMs: Long?,
    val gapCount: Int,
    val gapTimeMs: Long,
    val coveragePct: Int,
    val quality: QualityLevel,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
) {
    fun toModel() =
        ActivityStats(
            distanceM,
            durationMs.milliseconds,
            movingTimeMs.milliseconds,
            movingSpeedKmh,
            maxSpeedKmh,
            climb?.toModel(),
            farthestM,
            DataQuality(
                fixCount,
                medianIntervalMs?.milliseconds,
                gapCount,
                gapTimeMs.milliseconds,
                coveragePct,
                quality,
            ),
        )
}

internal data class StatsWithOuting(
    @Embedded val stats: ActivityStatsEntity,
    @Relation(entity = OutingEntity::class, parentColumns = ["outingId"], entityColumns = ["id"])
    val outing: OutingWithSubjects,
) {
    fun toModel() = AnimalOuting(outing.toModel(), stats.toModel())
}

internal data class StoredClimb(
    val gainM: Double,
    val lossM: Double,
    val lowestM: Double,
    val highestM: Double,
) {
    fun toModel() = Climb(gainM, lossM, lowestM, highestM)
}

/** `null` if nobody has computed it. */
internal fun List<ActivityStatsEntity>.toModel(): OutingActivity? {
    val user = find { it.subjectId == null } ?: return null
    val animals = mapNotNull { row -> row.subjectId?.let { SubjectId(it) to row.toModel() } }
    return OutingActivity(animals.toMap(), user.toModel())
}

internal fun OutingActivity.toEntities(
    outing: OutingId,
    version: Int,
): List<ActivityStatsEntity> =
    animals.map { (id, stats) -> stats.toEntity(outing, id, version) } + user.toEntity(outing, subject = null, version)

private fun ActivityStats.toEntity(
    outing: OutingId,
    subject: SubjectId?,
    version: Int,
) = ActivityStatsEntity(
    outingId = outing.value,
    subjectId = subject?.value,
    algorithmVersion = version,
    distanceM = distanceM,
    durationMs = duration.inWholeMilliseconds,
    movingTimeMs = movingTime.inWholeMilliseconds,
    movingSpeedKmh = movingSpeedKmh,
    maxSpeedKmh = maxSpeedKmh,
    climb = climb?.let { StoredClimb(it.gainM, it.lossM, it.lowestM, it.highestM) },
    farthestM = farthestM,
    fixCount = quality.fixes,
    medianIntervalMs = quality.interval?.inWholeMilliseconds,
    gapCount = quality.gaps,
    gapTimeMs = quality.gapTime.inWholeMilliseconds,
    coveragePct = quality.coveragePct,
    quality = quality.level,
)
