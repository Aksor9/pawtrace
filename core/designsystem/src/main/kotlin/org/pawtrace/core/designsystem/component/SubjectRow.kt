package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.clockDirectionText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.freshness.Freshness
import kotlin.time.Duration

@Composable
fun SubjectRow(
    state: SubjectRowState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
) {
    // With a very large font there is no room for two columns.
    val isStacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = TouchTarget.Critical)
            .padding(horizontal = Spacing.Medium, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
        verticalAlignment = if (isStacked) Alignment.Top else Alignment.CenterVertically,
    ) {
        SubjectAvatar(state.name, state.color, icon = icon, photoUri = state.photoUri)
        if (isStacked) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.XSmall)) {
                NameAndAge(state)
                Whereabouts(state)
            }
        } else {
            NameAndAge(state, Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
                Whereabouts(state)
            }
        }
    }
}

/** An animal in a list. What is `null` is not known, and is not shown. */
@Immutable
data class SubjectRowState(
    val name: String,
    val color: Color,
    val freshness: Freshness,
    /** Never missing if there is a position (P3). */
    val age: Duration? = null,
    /** With its unit, as the user prefers it. */
    val distance: String? = null,
    /** Direction to the animal from the top of the screen, clockwise. */
    val bearingDeg: Float? = null,
    val batteryPct: Int? = null,
    val isBatteryLow: Boolean = false,
    val photoUri: String? = null,
    /** Its positions do not arrive until the user checks it. */
    val isTrackerSuspect: Boolean = false,
)

@Composable
private fun NameAndAge(
    state: SubjectRowState,
    modifier: Modifier = Modifier,
) {
    Column(modifier, Arrangement.spacedBy(Spacing.XSmall)) {
        Text(
            state.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        FreshnessBadge(state.freshness)
        state.age?.let { Text(ageText(it), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp)) }
        if (state.isTrackerSuspect) Notice(stringResource(R.string.tracker_suspect))
    }
}

@Composable
private fun Whereabouts(state: SubjectRowState) {
    state.distance?.let { distance ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(distance, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            state.bearingDeg?.let { BearingArrow(it) }
        }
    }
    state.batteryPct?.let { BatteryBadge(it, state.isBatteryLow) }
}

@Composable
private fun BearingArrow(bearingDeg: Float) {
    val description = clockDirectionText(bearingDeg)
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier
            .size(ARROW_SIZE * LocalDensity.current.fontScale)
            .rotate(bearingDeg)
            .semantics { contentDescription = description },
    ) {
        val arrow =
            Path().apply {
                moveTo(size.width * 0.5f, size.height * 0.06f)
                lineTo(size.width * 0.86f, size.height * 0.92f)
                lineTo(size.width * 0.5f, size.height * 0.72f)
                lineTo(size.width * 0.14f, size.height * 0.92f)
                close()
            }
        drawPath(arrow, color)
    }
}

private val ARROW_SIZE = 20.dp
private const val STACKED_FONT_SCALE = 1.5f
