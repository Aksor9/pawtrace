package org.pawtrace.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

/** On every screen of the demo mode, so that nobody goes to look for an animal that does not exist (RF-SIM-03). */
@Composable
internal fun DemoBanner(onLeave: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), color = colors.tertiary, contentColor = colors.onTertiary) {
        FlowRow(
            Modifier.statusBarsPadding().padding(horizontal = Spacing.Medium),
            Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.demo_banner), style = MaterialTheme.typography.titleMedium)
            TextButton(
                onLeave,
                Modifier.heightIn(min = TouchTarget.Minimum),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiary),
            ) {
                Text(stringResource(R.string.demo_leave))
            }
        }
    }
}
