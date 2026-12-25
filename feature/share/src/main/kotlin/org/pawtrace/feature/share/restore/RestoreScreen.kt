package org.pawtrace.feature.share.restore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.feature.share.Busy
import org.pawtrace.feature.share.OpenWithPassword
import org.pawtrace.feature.share.Page
import org.pawtrace.feature.share.R
import org.pawtrace.feature.share.backup.Demo
import org.pawtrace.feature.share.restore.RestoreUiState.Locked
import org.pawtrace.feature.share.restore.RestoreUiState.Review
import org.pawtrace.feature.share.restore.RestoreUiState.Start

@Composable
internal fun RestoreScreen(
    state: RestoreUiState,
    actions: RestoreActions,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val isInside = state is Locked || state is Review
    val cancel = { actions.onEvent(RestoreUiEvent.Cancelled) }
    BackHandler(enabled = isInside, onBack = cancel)
    TitleBar(stringResource(R.string.restore_title), onBack = if (isInside) cancel else actions.onBack)
    when (state) {
        is RestoreUiState.Loading -> {
            SkeletonList()
        }

        is RestoreUiState.Demo -> {
            Demo()
        }

        is Start -> {
            Page { Start(state, actions.onOpenFile) }
        }

        is Locked -> {
            Page {
                OpenWithPassword(
                    stringResource(R.string.restore_locked),
                    stringResource(R.string.restore_reading),
                    state.unlocking,
                    onChange = { actions.onEvent(RestoreUiEvent.PasswordChanged(it)) },
                    onOpen = { actions.onEvent(RestoreUiEvent.PasswordConfirmed) },
                )
            }
        }

        is Review -> {
            Page { Review(state) { actions.onEvent(RestoreUiEvent.RestoreClicked) } }
        }

        is RestoreUiState.Restored -> {
            Page { Restored(actions.onBack) }
        }
    }
}

@Composable
private fun Start(
    state: Start,
    onOpenFile: () -> Unit,
) {
    Text(stringResource(R.string.restore_why))
    if (state.isReading) Busy(stringResource(R.string.restore_reading))
    state.error?.let { error -> Problem(error) { if (it == SuggestedAction.RETRY) onOpenFile() } }
    ActionButtonLarge(
        stringResource(R.string.restore_open_file),
        onOpenFile,
        Modifier.fillMaxWidth(),
        enabled = !state.isReading,
    )
}

@Composable
private fun Review(
    state: Review,
    onRestore: () -> Unit,
) {
    val summary = state.summary
    val saved = LocalContext.current.momentText(summary.createdAt, summary.now)
    Text(
        stringResource(R.string.restore_from, saved),
        Modifier.semantics {
            heading()
        },
        style = MaterialTheme.typography.headlineSmall,
    )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) { Content(summary) }
    Text(stringResource(R.string.restore_replaces))
    if (summary.knownAnimals > 0) {
        Notice(pluralStringResource(R.plurals.restore_known, summary.knownAnimals, summary.knownAnimals))
    }
    Channel(summary)
    if (state.isRestoring) Busy(stringResource(R.string.restore_working))
    state.error?.let { error -> Problem(error) { if (it == SuggestedAction.RETRY) onRestore() } }
    ActionButtonLarge(
        stringResource(R.string.restore_action),
        onRestore,
        Modifier.fillMaxWidth(),
        enabled = !state.isRestoring,
    )
}

/** What there is none of does not help to know which one it is, except the animals. */
@Composable
private fun Content(summary: BackupSummary) {
    val history = summary.history
    Text(pluralStringResource(R.plurals.restore_animals, summary.animals, summary.animals))
    Amount(R.plurals.restore_gateways, summary.gateways)
    Amount(R.plurals.restore_alerts, summary.alerts)
    Amount(R.plurals.restore_zones, summary.zones)
    Amount(R.plurals.restore_markers, summary.markers)
    Amount(R.plurals.restore_maps, summary.mapSources)
    if (history == null) {
        Text(stringResource(R.string.restore_no_history))
    } else {
        Text(pluralStringResource(R.plurals.restore_outings, history.outings, history.outings))
        Text(pluralStringResource(R.plurals.restore_positions, history.positions, history.positions))
    }
}

@Composable
private fun Amount(
    text: Int,
    amount: Int,
) {
    if (amount > 0) Text(pluralStringResource(text, amount, amount))
}

@Composable
private fun Channel(summary: BackupSummary) {
    val replaced = summary.replacedChannel
    when {
        summary.channel == null -> Notice(stringResource(R.string.restore_no_channel))
        replaced != null -> Notice(stringResource(R.string.restore_replaces_channel, summary.channel, replaced))
        else -> Text(stringResource(R.string.restore_channel, summary.channel))
    }
}

@Composable
private fun Restored(onBack: () -> Unit) {
    Done(stringResource(R.string.restore_done))
    Text(stringResource(R.string.restore_next))
    ActionButtonLarge(stringResource(R.string.restore_finish), onBack, Modifier.fillMaxWidth())
}
