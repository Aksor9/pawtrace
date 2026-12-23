package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.clockDirectionText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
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
        SubjectAvatar(state.name, state.color, icon = icon)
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
    state.batteryPct?.let { Battery(it, state.isBatteryLow) }
}

/** The animal in its colour, with its icon or its initial. */
@Composable
fun SubjectAvatar(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
) {
    val background = PawTraceTheme.subjectColor(color)
    val foreground = if (background.luminance() > READABLE_WITH_BLACK) Color.Black else Color.White
    Box(
        modifier
            .size(AVATAR_SIZE)
            .background(background, CircleShape)
            // Its colour can be the same as that of the screen.
            .border(PawTraceTheme.borders.normal, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clearAndSetSemantics {},
        Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, Modifier.size(28.dp), tint = foreground)
        } else {
            // It has to fit in the circle, whatever the size of the font.
            val size = with(LocalDensity.current) { 22.dp.toSp() }
            val style = MaterialTheme.typography.titleLarge.copy(fontSize = size, lineHeight = size)
            Text(name.take(1).uppercase(), color = foreground, style = style)
        }
    }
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

@Composable
private fun Battery(
    percent: Int,
    isLow: Boolean,
) {
    val template = if (isLow) R.string.battery_low_description else R.string.battery_description
    val description = stringResource(template, percent)
    val color = if (isLow) PawTraceTheme.status.lost else MaterialTheme.colorScheme.onSurfaceVariant
    val scale = LocalDensity.current.fontScale
    Row(
        Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.XSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLow) Text(LOW_BATTERY_MARK, color = color, style = MaterialTheme.typography.labelLarge)
        Canvas(Modifier.size(BATTERY_WIDTH * scale, BATTERY_HEIGHT * scale)) { drawBattery(color, percent) }
        Text(
            stringResource(R.string.battery_percent, percent),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private fun DrawScope.drawBattery(
    color: Color,
    percent: Int,
) {
    val line = 1.5.dp.toPx()
    val tip = Size(line, size.height / 3)
    val body = Size(size.width - tip.width, size.height)
    val outline = Rect(Offset.Zero, body).deflate(line / 2)
    drawRoundRect(color, outline.topLeft, outline.size, CornerRadius(2 * line), Stroke(line))
    drawRect(color, Offset(body.width, tip.height), tip)
    val inside = Rect(Offset.Zero, body).deflate(2 * line)
    drawRect(color, inside.topLeft, Size(inside.width * percent / FULL_BATTERY, inside.height))
}

internal val AVATAR_SIZE = 48.dp
private val ARROW_SIZE = 20.dp
private val BATTERY_WIDTH = 22.dp
private val BATTERY_HEIGHT = 12.dp
private const val FULL_BATTERY = 100
private const val STACKED_FONT_SCALE = 1.5f
private const val LOW_BATTERY_MARK = "!"

/** Above this luminance, black has more contrast than white. */
private const val READABLE_WITH_BLACK = 0.179f
