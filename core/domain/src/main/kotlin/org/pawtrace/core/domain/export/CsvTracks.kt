package org.pawtrace.core.domain.export

import org.pawtrace.core.common.codec.Csv
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject

/** Every position with all that is known about it, also those that the other formats leave out. */
internal object CsvTracks {
    private class Row(
        val subject: Subject,
        val fix: PositionFix,
        val outing: String?,
        val isInTrack: Boolean,
    )

    private val columns: List<Pair<String, Row.() -> Any?>> =
        listOf(
            "animal" to { Csv.text(subject.name) },
            "node" to { fix.nodeNum.userId },
            "outing" to { outing?.let(Csv::text) },
            "time" to { fix.fixTime },
            "received" to { fix.rxTime },
            "latitude" to { fix.position.latitudeText },
            "longitude" to { fix.position.longitudeText },
            "altitude_m" to { fix.altitudeM },
            "pdop" to { fix.pdop },
            "satellites_in_view" to { fix.satellitesInView },
            "precision_bits" to { fix.precisionBits },
            "snr_db" to { fix.reception.snr },
            "rssi_dbm" to { fix.reception.rssi },
            "hops" to { fix.reception.hopsAway },
            "source" to { fix.source.name.lowercase() },
            // The collar did not say when it was, so it is when it arrived.
            "time_approximate" to { fix.timeApproximate },
            "in_track" to { isInTrack },
        )

    fun of(tracks: Tracks): Sequence<String> =
        sequence {
            yield(Csv.row(columns.map { it.first }))
            tracks.animals.forEach { animal ->
                val good = animal.parts.flatten().toSet()
                animal.fixes.forEach { fix ->
                    val row = Row(animal.subject, fix, tracks.outingNames[fix.outingId], fix in good)
                    yield(Csv.row(columns.map { (_, value) -> row.value() }))
                }
            }
        }
}
