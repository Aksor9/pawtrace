package org.pawtrace.core.mapui.content

import androidx.compose.ui.graphics.Color
import org.pawtrace.core.domain.activity.ActivityRoute

/** The gaps are apart, because nobody knows what happened in them (RF-EST-03). */
fun ActivityRoute.toLines(
    name: String,
    color: Color,
): List<TrackLine> {
    val gaps = legs.zipWithNext { from, to -> listOf(from.last().position, to.first().position) }
    return gaps.map { TrackLine(color, it, isGap = true) } +
        legs.map { leg -> TrackLine(color, leg.map { it.position }, name = name) }
}
