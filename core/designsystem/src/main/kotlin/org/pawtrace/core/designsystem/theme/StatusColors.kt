package org.pawtrace.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.pawtrace.core.domain.freshness.Freshness

/** Colours with a meaning, which Material does not have. Always next to a shape or a text (RNF-A11Y-04). */
@Immutable
data class StatusColors(
    val live: Color,
    val delayed: Color,
    val stale: Color,
    val lost: Color,
    /** Critical actions, such as turning on the search mode. */
    val action: Color,
    val onAction: Color,
) {
    fun of(freshness: Freshness): Color =
        when (freshness) {
            Freshness.LIVE -> live
            Freshness.DELAYED -> delayed
            Freshness.STALE, Freshness.NO_DATA -> stale
            Freshness.LOST -> lost
        }
}
