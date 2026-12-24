package org.pawtrace.core.database.entity

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides

@Entity(tableName = "species")
internal data class SpeciesEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconKey: String,
    val maxSpeedKmh: Int?,
) {
    fun toModel() = Species(SpeciesId(id), name, iconKey, maxSpeedKmh)
}

internal fun Species.toEntity() = SpeciesEntity(id.value, name, iconKey, maxSpeedKmh)

@Entity(
    tableName = "subject",
    foreignKeys = [
        ForeignKey(
            entity = SpeciesEntity::class,
            parentColumns = ["id"],
            childColumns = ["speciesId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("speciesId")],
)
internal data class SubjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val speciesId: String,
    val colorArgb: Long,
    val iconKey: String,
    val photoUri: String?,
    val notes: String,
    val identification: String,
    @Embedded val overrides: OverridesEntity,
    val archived: Boolean,
) {
    fun toModel() =
        Subject(
            id = SubjectId(id),
            name = name,
            speciesId = SpeciesId(speciesId),
            color = ColorArgb(colorArgb),
            iconKey = iconKey,
            photoUri = photoUri,
            notes = notes,
            identification = identification,
            overrides = overrides.toModel(),
            archived = archived,
        )
}

/** Values that the subject changes for itself. `null` inherits. */
internal data class OverridesEntity(
    val expectedIntervalSec: Int?,
    val staleAfterIntervals: Int?,
    val lostAfterIntervals: Int?,
    val leashDistanceM: Int?,
    val lowBatteryPct: Int?,
    val outingModeEnabled: Boolean?,
) {
    fun toModel() =
        SubjectOverrides(
            expectedIntervalSec = expectedIntervalSec,
            staleAfterIntervals = staleAfterIntervals,
            lostAfterIntervals = lostAfterIntervals,
            leashDistanceM = leashDistanceM,
            lowBatteryPct = lowBatteryPct,
            outingModeEnabled = outingModeEnabled,
        )
}

internal fun Subject.toEntity() =
    SubjectEntity(
        id = id.value,
        name = name,
        speciesId = speciesId.value,
        colorArgb = color.value,
        iconKey = iconKey,
        photoUri = photoUri,
        notes = notes,
        identification = identification,
        overrides =
            OverridesEntity(
                expectedIntervalSec = overrides.expectedIntervalSec,
                staleAfterIntervals = overrides.staleAfterIntervals,
                lostAfterIntervals = overrides.lostAfterIntervals,
                leashDistanceM = overrides.leashDistanceM,
                lowBatteryPct = overrides.lowBatteryPct,
                outingModeEnabled = overrides.outingModeEnabled,
            ),
        archived = archived,
    )

@Entity(tableName = "subject_group")
internal data class GroupEntity(
    @PrimaryKey val id: String,
    val name: String,
)

@Entity(
    tableName = "group_member",
    primaryKeys = ["groupId", "subjectId"],
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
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
internal data class GroupMemberEntity(
    val groupId: String,
    val subjectId: String,
)

internal data class GroupWithMembers(
    @Embedded val group: GroupEntity,
    @Relation(parentColumns = ["id"], entityColumns = ["groupId"])
    val members: List<GroupMemberEntity>,
) {
    fun toModel() = SubjectGroup(GroupId(group.id), group.name, members.map { SubjectId(it.subjectId) }.toSet())
}
