package org.pawtrace.core.domain.export

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.pawtrace.core.domain.place.GeoJson
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject

/**
 * [RFC 7946](https://www.rfc-editor.org/rfc/rfc7946), with a line for each part of the way. The format has no
 * place for the times: they go in `coordinateProperties`, as other programs do. The altitude goes there too,
 * because that of a coordinate is over the ellipsoid and that of the collars is over the sea.
 */
internal object GeoJsonTracks {
    fun of(tracks: Tracks): Sequence<String> =
        sequence {
            yield("""{"type":"FeatureCollection","name":${JsonPrimitive(tracks.name)},"features":[""")
            var separator = "\n"
            tracks.animals.forEach { animal ->
                animal.parts.forEach { part ->
                    yield(separator + feature(animal.subject, part))
                    separator = ",\n"
                }
            }
            yield("\n]}\n")
        }

    private fun feature(
        subject: Subject,
        part: List<PositionFix>,
    ): JsonObject {
        val points = part.map { it.position }
        // A line needs two points.
        val geometry = if (points.size > 1) GeoJson.line(points) else GeoJson.point(points.first())
        return buildJsonObject {
            put("type", "Feature")
            put("geometry", geometry)
            put("properties", properties(subject, part))
        }
    }

    private fun properties(
        subject: Subject,
        part: List<PositionFix>,
    ) = buildJsonObject {
        put("name", subject.name)
        // The colour of the line in the maps that follow simplestyle.
        put("stroke", subject.color.hex)
        put("start", part.first().fixTime.toString())
        put("end", part.last().fixTime.toString())
        put(
            "coordinateProperties",
            buildJsonObject {
                put("times", JsonArray(part.map { JsonPrimitive(it.fixTime.toString()) }))
                if (part.any { it.altitudeM != null }) {
                    put(
                        "altitudesM",
                        JsonArray(
                            part.map { fix ->
                                fix.altitudeM?.let { JsonPrimitive(it) } ?: JsonNull
                            },
                        ),
                    )
                }
            },
        )
    }
}
