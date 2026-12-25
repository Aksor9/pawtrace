package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

/**
 * A short state of the system, such as the connection. The [icon] must be different in each state,
 * because the colour is not enough.
 *
 * @param onClick `null` if there is nothing else to see.
 */
@Composable
fun StatusChip(
    text: String,
    icon: Painter,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val border = BorderStroke(PawTraceTheme.borders.normal, colors.outlineVariant)
    val content = @Composable { ChipContent(text, icon, tone.color()) }
    if (onClick == null) {
        Surface(modifier, CircleShape, colors.surface, border = border, content = content)
    } else {
        val touchable = modifier.heightIn(min = TouchTarget.Minimum).semantics { role = Role.Button }
        Surface(onClick, touchable, shape = CircleShape, color = colors.surface, border = border, content = content)
    }
}

/** How good the news of a [StatusChip] are. */
enum class StatusTone { NEUTRAL, GOOD, WARNING, CRITICAL }

@Composable
private fun ChipContent(
    text: String,
    icon: Painter,
    color: Color,
) {
    Row(
        modifier = Modifier.padding(start = 12.dp, end = Spacing.Medium, top = Spacing.Small, bottom = Spacing.Small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = color)
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun StatusTone.color(): Color =
    when (this) {
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        StatusTone.GOOD -> PawTraceTheme.status.live
        StatusTone.WARNING -> PawTraceTheme.status.delayed
        StatusTone.CRITICAL -> PawTraceTheme.status.lost
    }
