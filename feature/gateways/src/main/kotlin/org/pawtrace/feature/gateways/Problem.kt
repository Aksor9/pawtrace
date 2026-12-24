package org.pawtrace.feature.gateways

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.designsystem.R as DesignR

/** Something to know that does not stop anything. */
@Composable
internal fun Notice(text: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Icon(painterResource(DesignR.drawable.ic_warning), contentDescription = null)
        Text(text)
    }

/** An [error] inside the content, with what it suggests, unless that is only to read it. */
@Composable
internal fun Problem(
    error: AppError,
    onAction: (SuggestedAction) -> Unit,
) {
    val action = error.suggestedAction
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
            Icon(painterResource(DesignR.drawable.ic_warning), contentDescription = null)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                Text(stringResource(error.message))
                if (action != SuggestedAction.DISMISS) {
                    OutlinedButton({ onAction(action) }, Modifier.heightIn(min = TouchTarget.Critical)) {
                        Text(stringResource(action.label), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
