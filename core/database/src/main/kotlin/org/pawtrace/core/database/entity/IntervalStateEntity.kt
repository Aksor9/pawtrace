package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.time.Instant

/** The names are those of SDD §10.6. */
@Entity(
    tableName = "tracker_interval_state",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class IntervalStateEntity(
    @PrimaryKey val nodeNum: Long,
    val profile: IntervalProfile,
    val status: IntervalStatus,
    val requestedPositionSecs: Int,
    val requestedGpsSecs: Int,
    val originalPositionSecs: Int?,
    val originalGpsSecs: Int?,
    val smartBroadcast: Boolean,
    val attempts: Int,
    val requestedAt: Instant,
    val attemptedAt: Instant?,
    val confirmedAt: Instant?,
    val failedAt: Instant?,
    val expiresAt: Instant?,
) {
    fun toModel() =
        IntervalState(
            node = NodeNum(nodeNum),
            profile = profile,
            requested = TrackerIntervals(requestedPositionSecs, requestedGpsSecs),
            requestedAt = requestedAt,
            status = status,
            original =
                if (originalPositionSecs != null && originalGpsSecs != null) {
                    TrackerIntervals(originalPositionSecs, originalGpsSecs)
                } else {
                    null
                },
            hasSmartBroadcast = smartBroadcast,
            attempts = attempts,
            attemptedAt = attemptedAt,
            confirmedAt = confirmedAt,
            failedAt = failedAt,
            expiresAt = expiresAt,
        )
}

internal fun IntervalState.toEntity() =
    IntervalStateEntity(
        nodeNum = node.value,
        profile = profile,
        status = status,
        requestedPositionSecs = requested.positionSec,
        requestedGpsSecs = requested.gpsSec,
        originalPositionSecs = original?.positionSec,
        originalGpsSecs = original?.gpsSec,
        smartBroadcast = hasSmartBroadcast,
        attempts = attempts,
        requestedAt = requestedAt,
        attemptedAt = attemptedAt,
        confirmedAt = confirmedAt,
        failedAt = failedAt,
        expiresAt = expiresAt,
    )
