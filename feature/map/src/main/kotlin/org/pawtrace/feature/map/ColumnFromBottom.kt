package org.pawtrace.feature.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * At the bottom of the free room. What does not fit is not there, and the first to go are those at the top. So the
 * most important goes last.
 */
@Composable
internal fun ColumnFromBottom(
    spacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { measurables, constraints ->
    val gap = spacing.roundToPx()
    val room = constraints.maxHeight
    val shown = mutableListOf<Placeable>()
    var height = 0
    for (measurable in measurables.reversed()) {
        val item = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
        val total = height + item.height + if (shown.isEmpty()) 0 else gap
        if (total > room) break
        shown += item
        height = total
    }
    layout(shown.maxOfOrNull { it.width } ?: 0, height) {
        var bottom = height
        shown.forEach { item ->
            item.placeRelative(0, bottom - item.height)
            bottom -= item.height + gap
        }
    }
}
