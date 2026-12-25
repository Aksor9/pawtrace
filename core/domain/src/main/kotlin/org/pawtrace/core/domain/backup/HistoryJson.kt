package org.pawtrace.core.domain.backup

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.domain.sharing.nodeOf
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import kotlin.time.Instant

/** Each of the other lines of a backup (ADR-015). */
@Serializable
internal class HistoryPartJson(
    val part: Int,
    val outings: List<OutingJson> = emptyList(),
    /** Where the user went, in each outing. */
    val track: Map<String, List<TrackPointJson>> = emptyMap(),
    val positions: List<PositionJson> = emptyList(),
    val isLast: Boolean = false,
) {
    fun toModel() =
        HistoryPart(
            part,
            outings.map { it.toModel() },
            track.flatMap { (outing, points) -> points.map { UserTrackPoint(OutingId(outing), it.toModel()) } },
            positions.map { it.toModel() },
            isLast,
        )

    companion object {
        fun of(part: HistoryPart) =
            with(part) {
                HistoryPartJson(
                    number,
                    outings.map(OutingJson::of),
                    track.groupBy({ it.outingId.value }) { TrackPointJson.of(it.location) },
                    positions.map(PositionJson::of),
                    isLast,
                )
            }
    }
}

@Serializable
internal class OutingJson(
    val id: String,
    val name: String,
    val start: String,
    val end: String? = null,
    val animals: List<String> = emptyList(),
    val notes: String = "",
    val gateway: String? = null,
    val gaps: List<GapJson> = emptyList(),
    /** What the user left out of the activity. */
    val cut: CutJson? = null,
) {
    fun toModel() =
        PastOuting(
            Outing(
                OutingId(id),
                name,
                Instant.parse(start),
                end?.let(Instant::parse),
                animals.map(::SubjectId).toSet(),
                notes,
                gateway?.let(::GatewayId),
                cut?.toModel() ?: OutingCut(),
            ),
            gaps.map { TrackingGap(Instant.parse(it.start), it.end?.let(Instant::parse)) },
        )

    companion object {
        fun of(past: PastOuting) =
            with(past.outing) {
                OutingJson(
                    id.value,
                    name,
                    startedAt.toString(),
                    endedAt?.toString(),
                    subjects.map { it.value },
                    notes,
                    gatewayId?.value,
                    past.gaps.map { GapJson(it.startedAt.toString(), it.endedAt?.toString()) },
                    cut.takeIf { it != OutingCut() }?.let(CutJson::of),
                )
            }
    }
}

@Serializable
internal class CutJson(
    val from: String? = null,
    val until: String? = null,
    val animals: List<String> = emptyList(),
) {
    fun toModel() = OutingCut(from?.let(Instant::parse), until?.let(Instant::parse), animals.map(::SubjectId).toSet())

    companion object {
        fun of(cut: OutingCut) = CutJson(cut.from?.toString(), cut.until?.toString(), cut.subjects.map { it.value })
    }
}

@Serializable
internal class GapJson(
    val start: String,
    val end: String? = null,
)

@Serializable
internal class TrackPointJson(
    val latE7: Int,
    val lonE7: Int,
    val time: String,
    val altitudeM: Double? = null,
    val accuracyM: Double? = null,
) {
    fun toModel() = UserLocation(positionOf(latE7, lonE7), Instant.parse(time), accuracyM, altitudeM)

    companion object {
        fun of(location: UserLocation) =
            with(location) {
                TrackPointJson(position.latE7, position.lonE7, time.toString(), altitudeM, accuracyM)
            }
    }
}

/** There can be hundreds of thousands, so it only says what is not usual. */
@Serializable
internal class PositionJson(
    val node: String,
    val latE7: Int,
    val lonE7: Int,
    val time: String,
    /** When it arrived, if it is not the same. */
    val received: String? = null,
    val isTimeApproximate: Boolean = false,
    val source: PositionSource = PositionSource.RADIO,
    val animal: String? = null,
    val outing: String? = null,
    val altitudeM: Int? = null,
    val pdop: Double? = null,
    val satellites: Int? = null,
    val precisionBits: Int? = null,
    val snr: Float? = null,
    val rssi: Int? = null,
    val hops: Int? = null,
    val channel: Int? = null,
    val channelHash: Int? = null,
    val packet: Long? = null,
    val gateway: String? = null,
) {
    fun toModel(): PositionFix {
        val at = Instant.parse(time)
        return PositionFix(
            nodeNum = nodeOf(node),
            position = positionOf(latE7, lonE7),
            fixTime = at,
            rxTime = received?.let(Instant::parse) ?: at,
            source = source,
            timeApproximate = isTimeApproximate,
            subjectId = animal?.let(::SubjectId),
            outingId = outing?.let(::OutingId),
            altitudeM = altitudeM,
            pdop = pdop,
            satellitesInView = satellites,
            precisionBits = precisionBits,
            reception = Reception(snr, rssi, hops),
            channel = channel?.let { ChannelRef(it, channelHash) },
            packetId = packet,
            gatewayId = gateway?.let(::GatewayId),
        )
    }

    companion object {
        fun of(fix: PositionFix) =
            PositionJson(
                node = fix.nodeNum.userId,
                latE7 = fix.position.latE7,
                lonE7 = fix.position.lonE7,
                time = fix.fixTime.toString(),
                received = fix.rxTime.takeIf { it != fix.fixTime }?.toString(),
                isTimeApproximate = fix.timeApproximate,
                source = fix.source,
                animal = fix.subjectId?.value,
                outing = fix.outingId?.value,
                altitudeM = fix.altitudeM,
                pdop = fix.pdop,
                satellites = fix.satellitesInView,
                precisionBits = fix.precisionBits,
                snr = fix.reception.snr,
                rssi = fix.reception.rssi,
                hops = fix.reception.hopsAway,
                channel = fix.channel?.index,
                channelHash = fix.channel?.hash,
                packet = fix.packetId,
                gateway = fix.gatewayId?.value,
            )
    }
}
