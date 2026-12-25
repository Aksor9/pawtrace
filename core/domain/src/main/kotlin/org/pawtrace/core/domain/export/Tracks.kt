package org.pawtrace.core.domain.export

import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** What the user wants to take out of the app (RF-EXP-01). */
public sealed interface TrackSelection {
    /**
     * @param subject `null` for all its animals.
     * @param part `null` for all of it.
     */
    public data class OfOuting(
        public val id: OutingId,
        public val subject: SubjectId? = null,
        public val part: ClosedRange<Instant>? = null,
    ) : TrackSelection

    /** Everything that is stored about it. */
    public data class OfAnimal(
        public val id: SubjectId,
    ) : TrackSelection
}

public enum class TrackFormat(
    public val extension: String,
    public val mimeType: String,
    /** Whether it has every position, or only the way that the good ones make. */
    public val hasEverything: Boolean,
) {
    /** For GPS devices, map apps and sports apps. */
    GPX("gpx", "application/gpx+xml", hasEverything = false),

    /** For maps on the web and geographic programs. */
    GEOJSON("geojson", "application/geo+json", hasEverything = false),

    /** For spreadsheets. */
    CSV("csv", "text/csv", hasEverything = true),
}

/** The positions that are going to a file. */
public class Tracks internal constructor(
    public val name: String,
    /** When the outing was, or now for everything about an animal. */
    public val at: Instant,
    internal val animals: List<AnimalTrack>,
    internal val outingNames: Map<OutingId, String>,
) {
    /** So that nobody saves a file with nothing in it. */
    public fun isEmpty(format: TrackFormat): Boolean =
        animals.all { if (format.hasEverything) it.fixes.isEmpty() else it.parts.isEmpty() }
}

/**
 * @property fixes oldest first.
 * @property parts the way that it did, as the map draws it: without the positions that can not be, and cut
 *   where nobody knows where it was.
 */
internal class AnimalTrack(
    val subject: Subject,
    val fixes: List<PositionFix>,
    val parts: List<List<PositionFix>>,
)
