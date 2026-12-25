package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import kotlin.time.Instant

/** It has no relation with the nodes, because it is about what happened and not about what the app knows. */
@Entity(tableName = "packet_log")
internal data class PacketLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Instant,
    val direction: PacketDirection,
    val kind: PacketKind,
    val port: Int?,
    val source: Long?,
    val destination: Long?,
    val sizeBytes: Int,
    val snr: Float?,
    val rssi: Int?,
    val hopsAway: Int?,
) {
    fun toModel() =
        PacketRecord(
            at,
            direction,
            kind,
            port,
            source?.let(::NodeNum),
            destination?.let(::NodeNum),
            sizeBytes,
            Reception(snr, rssi, hopsAway),
        )
}

internal fun PacketRecord.toEntity() =
    PacketLogEntity(
        at = at,
        direction = direction,
        kind = kind,
        port = port,
        source = source?.value,
        destination = destination?.value,
        sizeBytes = sizeBytes,
        snr = reception.snr,
        rssi = reception.rssi,
        hopsAway = reception.hopsAway,
    )
