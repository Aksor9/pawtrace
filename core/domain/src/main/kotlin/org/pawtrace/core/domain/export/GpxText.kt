package org.pawtrace.core.domain.export

import org.pawtrace.core.common.codec.Xml
import org.pawtrace.core.model.PositionFix
import kotlin.time.Instant

/** [GPX 1.1](https://www.topografix.com/GPX/1/1/). Its schema also fixes the order of the elements. */
internal object GpxText {
    /** In pieces, because a whole season does not fit twice in the memory. */
    fun of(
        tracks: Tracks,
        createdAt: Instant,
    ): Sequence<String> =
        sequence {
            yield(HEAD)
            yield("<metadata><name>${Xml.text(tracks.name)}</name><time>$createdAt</time></metadata>\n")
            tracks.animals.filter { it.parts.isNotEmpty() }.forEach { animal ->
                yield("<trk><name>${Xml.text(animal.subject.name)}</name>\n")
                animal.parts.forEach { part ->
                    yield("<trkseg>\n")
                    part.forEach { yield(point(it)) }
                    yield("</trkseg>\n")
                }
                yield("</trk>\n")
            }
            yield("</gpx>\n")
        }

    private fun point(fix: PositionFix): String =
        buildString {
            append("""<trkpt lat="${fix.position.latitudeText}" lon="${fix.position.longitudeText}">""")
            fix.altitudeM?.let { append("<ele>$it</ele>") }
            append("<time>${fix.fixTime}</time>")
            // The satellites in view are not those of the GPX, which counts the ones that were used.
            fix.pdop?.let { append("<pdop>${it.toBigDecimal().toPlainString()}</pdop>") }
            append("</trkpt>\n")
        }

    private val HEAD =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="PawTrace" xmlns="http://www.topografix.com/GPX/1/1"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd">

        """.trimIndent()
}
