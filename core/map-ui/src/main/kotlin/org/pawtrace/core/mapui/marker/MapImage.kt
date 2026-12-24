package org.pawtrace.core.mapui.marker

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.mapui.content.SubjectMarker

/** A picture on the map. Things that look the same share it, by its [id]. */
internal sealed interface MapImage {
    val id: String

    data class OfSubject(
        val color: Color,
        val iconKey: String,
        val initial: String,
        val freshness: Freshness,
        val isSelected: Boolean,
    ) : MapImage {
        override val id = "subject/${color.toArgb()}/$iconKey/$initial/$freshness/$isSelected"
    }

    /**
     * A name is a picture because the letters that come with the map only cover three alphabets, and one that is
     * missing would hide everything around. The phone can write any name.
     */
    data class OfName(
        val name: String,
    ) : MapImage {
        override val id = "name/$name"
    }

    /** Several animals, with the worst of their states. */
    data class OfGroup(
        val worst: Freshness,
    ) : MapImage {
        override val id = "group/$worst"
    }

    data class OfUser(
        val hasHeading: Boolean,
    ) : MapImage {
        override val id = "user/$hasHeading"
    }

    data class OfPlace(
        val iconKey: String,
    ) : MapImage {
        override val id = "place/$iconKey"
    }

    /** A node that no animal wears. */
    data object OfNode : MapImage {
        override val id = "node"
    }

    companion object {
        /** Those that do not depend on the animals. */
        val Fixed: List<MapImage> =
            Freshness.entries.map(::OfGroup) + listOf(OfUser(hasHeading = false), OfUser(hasHeading = true), OfNode)

        fun of(marker: SubjectMarker) =
            OfSubject(
                color = marker.color,
                iconKey = marker.iconKey,
                initial = marker.name.take(1).uppercase(),
                freshness = marker.freshness,
                isSelected = marker.isSelected,
            )
    }
}
