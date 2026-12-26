package org.pawtrace.core.designsystem.component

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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget

/**
 * Something to know that does not stop anything.
 *
 * @param isNews it has just happened, so a screen reader says it without anybody looking for it.
 */
@Composable
fun Notice(
    text: String,
    isNews: Boolean = false,
) = Row(
    if (isNews) news() else Modifier,
    Arrangement.spacedBy(Spacing.Small),
) {
    Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
    Text(text)
}

private fun news() = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }

/** Something that has gone well. */
@Composable
fun Done(text: String) =
    Row(
        news(),
        Arrangement.spacedBy(Spacing.Small),
    ) {
        Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null)
        Text(text)
    }

/** An [error] inside the content, with what it suggests, unless that is only to read it. */
@Composable
fun Problem(
    error: AppError,
    onAction: (SuggestedAction) -> Unit,
) {
    val action = error.suggestedAction
    Warning(
        stringResource(error.message),
        actionText = if (action == SuggestedAction.DISMISS) null else stringResource(action.label),
    ) { onAction(action) }
}

/** Something that needs the attention of the user, with what can be done, if there is anything. */
@Composable
fun Warning(
    text: String,
    actionText: String? = null,
    onAction: () -> Unit = {},
) = Card(
    Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.errorContainer),
) {
    Row(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (actionText != null) {
                OutlinedButton(onAction, Modifier.heightIn(min = TouchTarget.Critical)) {
                    Text(actionText, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
