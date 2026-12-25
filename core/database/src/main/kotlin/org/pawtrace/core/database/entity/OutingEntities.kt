package org.pawtrace.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import kotlin.time.Instant

@Entity(tableName = "outing", indices = [Index("endedAt"), Index("startedAt")])
internal data class OutingEntity(
    @PrimaryKey val id: String,
    val name: String,
    val startedAt: Instant,
    val endedAt: Instant?,
    val notes: String,
    val gatewayId: String? = null,
    /** The activity before this does not count. */
    val cutFrom: Instant? = null,
    val cutUntil: Instant? = null,
    /** Another one after each change of what its activity depends on. */
    @ColumnInfo(defaultValue = "0") val revision: Long = 0,
)

internal fun Outing.toEntity() =
    OutingEntity(id.value, name, startedAt, endedAt, notes, gatewayId?.value, cut.from, cut.until)

@Entity(
    tableName = "outing_subject",
    primaryKeys = ["outingId", "subjectId"],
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
    indices = [Index("subjectId")],
)
internal data class OutingSubjectEntity(
    val outingId: String,
    val subjectId: String,
    /** Its activity does not count. */
    @ColumnInfo(defaultValue = "0") val isLeftOut: Boolean = false,
)

/** At most one of each outing is open. */
@Entity(
    tableName = "outing_gap",
    foreignKeys = [
        ForeignKey(
            entity = OutingEntity::class,
            parentColumns = ["id"],
            childColumns = ["outingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("outingId")],
)
internal data class OutingGapEntity(
    val outingId: String,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
) {
    fun toModel() = TrackingGap(startedAt, endedAt)
}

/** Where the user was. The outing and the moment say which one it is. */
@Entity(
    tableName = "user_track_point",
    foreignKeys = [
        ForeignKey(
            entity = OutingEntity::class,
            parentColumns = ["id"],
            childColumns = ["outingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("outingId", "time", unique = true)],
)
internal data class UserTrackPointEntity(
    val outingId: String,
    val time: Instant,
    val latE7: Int,
    val lonE7: Int,
    val altitudeM: Double?,
    val accuracyM: Double?,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
) {
    fun toModel() = UserTrackPoint(OutingId(outingId), UserLocation(LatLonE7(latE7, lonE7), time, accuracyM, altitudeM))
}

internal fun UserTrackPoint.toEntity() =
    with(location) {
        UserTrackPointEntity(outingId.value, time, position.latE7, position.lonE7, altitudeM, accuracyM)
    }

internal data class OutingWithSubjects(
    @Embedded val outing: OutingEntity,
    @Relation(parentColumns = ["id"], entityColumns = ["outingId"])
    val subjects: List<OutingSubjectEntity>,
) {
    fun toModel() =
        Outing(
            id = OutingId(outing.id),
            name = outing.name,
            startedAt = outing.startedAt,
            endedAt = outing.endedAt,
            subjects = subjects.map { SubjectId(it.subjectId) }.toSet(),
            notes = outing.notes,
            gatewayId = outing.gatewayId?.let(::GatewayId),
            cut =
                OutingCut(
                    outing.cutFrom,
                    outing.cutUntil,
                    subjects.filter { it.isLeftOut }.map { SubjectId(it.subjectId) }.toSet(),
                ),
        )
}
