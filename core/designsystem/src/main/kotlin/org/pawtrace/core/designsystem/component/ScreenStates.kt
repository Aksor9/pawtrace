package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing

// The states of a screen that has no content to show (SDD §14.5).

/** There is nothing yet: it explains why and offers the way out. */
@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    icon: Painter = painterResource(R.drawable.ic_paw),
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Message(title, icon, colors.onPrimaryContainer, colors.primaryContainer, modifier) {
        Text(text, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** Something failed: it says what in plain words and offers what the error suggests. */
@Composable
fun ErrorState(
    error: AppError,
    onAction: (SuggestedAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val icon = painterResource(R.drawable.ic_warning)
    Message(stringResource(error.message), icon, colors.onErrorContainer, colors.errorContainer, modifier) {
        Text(
            stringResource(R.string.error_code, error.code),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        ActionButtonLarge(stringResource(error.suggestedAction.label), { onAction(error.suggestedAction) })
    }
}

@Composable
private fun Message(
    title: String,
    icon: Painter,
    iconColor: Color,
    iconBackground: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(Spacing.Large),
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .background(iconBackground, CircleShape)
                .surfaceBorder(CircleShape),
            Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, Modifier.size(36.dp), tint = iconColor)
        }
        Text(
            title,
            Modifier.semantics { heading() },
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge,
        )
        content()
    }
}

/** Placeholder of a list that loads. It does not move, to save battery and not to distract. */
@Composable
fun SkeletonList(
    modifier: Modifier = Modifier,
    rows: Int = SKELETON_ROWS,
) {
    val description = stringResource(R.string.loading)
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
    ) {
        repeat(rows) {
            Row(
                Modifier.fillMaxWidth().padding(Spacing.Medium),
                horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Bone(Modifier.size(AVATAR_SIZE))
                Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.Small)) {
                    Bone(Modifier.fillMaxWidth(LONG_BONE).height(18.dp))
                    Bone(Modifier.fillMaxWidth(SHORT_BONE).height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun Bone(modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape))
}

/** Only where the theme needs lines to tell surfaces apart. */
@Composable
internal fun Modifier.surfaceBorder(shape: Shape): Modifier {
    val width = PawTraceTheme.borders.surface
    return if (width > 0.dp) border(width, MaterialTheme.colorScheme.outlineVariant, shape) else this
}

private const val SKELETON_ROWS = 3
private const val LONG_BONE = 0.6f
private const val SHORT_BONE = 0.4f
