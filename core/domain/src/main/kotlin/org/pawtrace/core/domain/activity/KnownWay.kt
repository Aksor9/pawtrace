package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.PositionFix

/** The good positions of these ones, cut where nobody knows the way. Each part has one or more. */
internal fun ActivityRules.knownPartsOf(
    fixes: Collection<PositionFix>,
    global: AppSettings,
): List<List<PositionFix>> {
    val filter = filter()
    val good = fixes.sortedBy { it.fixTime }.filter { filter.accepts(it.toTrackPoint(global)) }
    val longest = longestStep(StepTimes.of(good.map { it.toTrackPoint(global) }).median)
    val parts = mutableListOf<MutableList<PositionFix>>()
    good.forEach { fix ->
        val part = parts.lastOrNull()?.takeIf { fix.fixTime - it.last().fixTime <= longest }
        if (part == null) parts += mutableListOf(fix) else part += fix
    }
    return parts
}
