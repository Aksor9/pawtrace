package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

/**
 * The main action of a screen, for gloves and hurry.
 *
 * @param urgent for actions of an emergency, such as looking for a lost animal.
 */
@Composable
fun ActionButtonLarge(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    urgent: Boolean = false,
    enabled: Boolean = true,
) {
    val status = PawTraceTheme.status
    val colors =
        if (urgent) {
            ButtonDefaults.buttonColors(containerColor = status.action, contentColor = status.onAction)
        } else {
            ButtonDefaults.buttonColors()
        }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget.Critical),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = colors,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, Modifier.size(24.dp))
            Spacer(Modifier.width(Spacing.Small))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/** One that does not compete with the main one of the screen, but also for gloves. */
@Composable
fun SecondaryActionLarge(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    enabled: Boolean = true,
) = OutlinedButton(
    onClick,
    modifier.heightIn(min = TouchTarget.Critical),
    enabled,
    shape = RoundedCornerShape(16.dp),
) {
    if (icon != null) {
        Icon(icon, contentDescription = null, Modifier.size(24.dp))
        Spacer(Modifier.width(Spacing.Small))
    }
    Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}
