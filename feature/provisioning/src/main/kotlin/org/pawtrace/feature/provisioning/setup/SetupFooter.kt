package org.pawtrace.feature.provisioning.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.feature.provisioning.R

/** How the write goes, and the button for the next step, wherever the rest is scrolled to. */
@Composable
internal fun SetupFooter(
    content: NodeSetupUiState.Content,
    onEvent: (NodeSetupUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, Arrangement.spacedBy(Spacing.Small)) {
    when (val progress = content.progress) {
        is SetupProgress.Writing -> {
            Busy(stringResource(R.string.setup_writing))
        }

        is SetupProgress.Restarting -> {
            Busy(stringResource(R.string.setup_restarting))
        }

        is SetupProgress.Failed -> {
            Failure(R.string.setup_failed, progress.error)
            WriteButton(stringResource(R.string.setup_write_again), onEvent)
        }

        is SetupProgress.Unchecked -> {
            Failure(R.string.setup_unchecked, progress.error)
            ActionButtonLarge(
                stringResource(R.string.setup_check),
                { onEvent(NodeSetupUiEvent.CheckClicked) },
                Modifier.fillMaxWidth(),
            )
        }

        is SetupProgress.Done, is SetupProgress.None -> {
            Write(content.plan, onEvent)
        }
    }
}

@Composable
private fun Write(
    plan: SetupPlan,
    onEvent: (NodeSetupUiEvent) -> Unit,
) {
    if (plan.isEmpty) return
    if (plan.changes.isEmpty()) {
        // A write that failed half-way can look finished, although the node has not saved it.
        SecondaryActionLarge(
            stringResource(R.string.setup_write_again),
            { onEvent(NodeSetupUiEvent.WriteClicked) },
            Modifier.fillMaxWidth(),
        )
    } else {
        Text(
            stringResource(R.string.setup_restart_note),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        WriteButton(pluralStringResource(R.plurals.setup_write, plan.changes.size, plan.changes.size), onEvent)
    }
}

@Composable
private fun WriteButton(
    text: String,
    onEvent: (NodeSetupUiEvent) -> Unit,
) = ActionButtonLarge(text, { onEvent(NodeSetupUiEvent.WriteClicked) }, Modifier.fillMaxWidth())

@Composable
private fun Busy(text: String) {
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    LinearProgressIndicator(Modifier.fillMaxWidth())
}

/** The cause, and what it means for the node. */
@Composable
private fun Failure(
    text: Int,
    error: AppError,
) = Warning(stringResource(R.string.setup_failure, stringResource(error.message), stringResource(text)))
