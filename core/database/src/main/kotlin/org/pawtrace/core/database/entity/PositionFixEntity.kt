package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

@Entity(
    tableName = "position_fix",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["nodeNum"],
            childColumns = ["nodeNum"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = OutingEntity::class,
            parentColumns = ["id"],
            childColumns = ["outingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("subjectId", "fixTime"),
        Index("outingId", "subjectId", "fixTime"),
        Index("nodeNum", "fixTime"),
        Index("nodeNum", "dedupKey", unique = true),
    ],
)
internal data class PositionFixEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nodeNum: Long,
    val subjectId: String?,
    val outingId: String?,
    val latE7: Int,
    val lonE7: Int,
    val altitudeM: Int?,
    val fixTime: Instant,
    val rxTime: Instant,
    val timeApproximate: Boolean,
    val source: PositionSource,
    val precisionBits: Int?,
    val pdop: Double?,
    val satellitesInView: Int?,
    val snr: Float?,
    val rssi: Int?,
    val hopsAway: Int?,
    val channelIndex: Int?,
    val channelHash: Int?,
    val packetId: Long?,
    val gatewayId: String?,
    /**
     * What makes the position unique in its node. It is never null, because SQLite lets nulls repeat in a
     * unique index and Room can not declare a partial one.
     */
    val dedupKey: String,
) {
    fun toModel() =
        PositionFix(
            nodeNum = NodeNum(nodeNum),
            position = LatLonE7(latE7, lonE7),
            fixTime = fixTime,
            rxTime = rxTime,
            source = source,
            timeApproximate = timeApproximate,
            subjectId = subjectId?.let(::SubjectId),
            outingId = outingId?.let(::OutingId),
            altitudeM = altitudeM,
            pdop = pdop,
            satellitesInView = satellitesInView,
            precisionBits = precisionBits,
            reception = Reception(snr, rssi, hopsAway),
            channel = channelIndex?.let { ChannelRef(it, channelHash) },
            packetId = packetId,
            gatewayId = gatewayId?.let(::GatewayId),
        )
}

internal fun PositionFix.toEntity() =
    PositionFixEntity(
        nodeNum = nodeNum.value,
        subjectId = subjectId?.value,
        outingId = outingId?.value,
        latE7 = position.latE7,
        lonE7 = position.lonE7,
        altitudeM = altitudeM,
        fixTime = fixTime,
        rxTime = rxTime,
        timeApproximate = timeApproximate,
        source = source,
        precisionBits = precisionBits,
        pdop = pdop,
        satellitesInView = satellitesInView,
        snr = reception.snr,
        rssi = reception.rssi,
        hopsAway = reception.hopsAway,
        channelIndex = channel?.index,
        channelHash = channel?.hash,
        packetId = packetId,
        gatewayId = gatewayId?.value,
        dedupKey = dedupKey(),
    )

private fun PositionFix.dedupKey(): String =
    packetId?.let { "packet:$it" }
        ?: "fix:${fixTime.toEpochMilliseconds()}:${position.latE7}:${position.lonE7}"
