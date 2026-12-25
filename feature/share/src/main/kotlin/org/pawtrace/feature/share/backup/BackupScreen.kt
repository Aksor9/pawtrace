package org.pawtrace.feature.share.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.phone.NoScreenshots
import org.pawtrace.feature.share.Busy
import org.pawtrace.feature.share.Form
import org.pawtrace.feature.share.Inset
import org.pawtrace.feature.share.NewPassword
import org.pawtrace.feature.share.R
import org.pawtrace.feature.share.backup.BackupUiState.Ready
import org.pawtrace.feature.share.isShortPassword

/** @param onSave asks first who holds the phone, if the file has the keys, and then where it goes. */
@Composable
internal fun BackupScreen(
    state: BackupUiState,
    onEvent: (BackupUiEvent) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.backup_title), onBack = onBack)
    when (state) {
        is BackupUiState.Loading -> SkeletonList()
        is BackupUiState.Demo -> Demo()
        is Ready -> Choice(state, onEvent, onSave)
    }
}

/** Nor is there where to restore them. */
@Composable
internal fun Demo() = EmptyState(stringResource(R.string.backup_demo), stringResource(R.string.backup_demo_text))

@Composable
private fun Choice(
    state: Ready,
    onEvent: (BackupUiEvent) -> Unit,
    onSave: () -> Unit,
) = Form {
    // The password is on the screen.
    NoScreenshots()
    val isWorking = state.progress is BackupProgress.Working
    val hasPassword = state.password.revealText().isNotEmpty()
    Inset {
        Text(stringResource(R.string.backup_why))
        Text(stringResource(R.string.backup_without))
    }
    SwitchRow(
        stringResource(R.string.backup_history),
        state.withHistory,
        stringResource(R.string.backup_history_help),
        isEnabled = !isWorking,
    ) { onEvent(BackupUiEvent.HistorySwitched(it)) }
    Inset {
        NewPassword(
            state.password,
            stringResource(R.string.backup_password_help),
            onChange = { onEvent(BackupUiEvent.PasswordChanged(it)) },
            isEnabled = !isWorking,
        )
        Notice(stringResource(if (hasPassword) R.string.backup_with_keys else R.string.backup_without_keys))
        Progress(state.progress, onSave)
        ActionButtonLarge(
            stringResource(R.string.backup_save),
            onSave,
            Modifier.fillMaxWidth(),
            enabled = !isWorking && !state.password.isShortPassword,
        )
    }
}

@Composable
private fun Progress(
    progress: BackupProgress,
    onSave: () -> Unit,
) {
    when (progress) {
        is BackupProgress.None -> {}

        is BackupProgress.Working -> {
            Busy(stringResource(R.string.backup_working))
        }

        is BackupProgress.Saved -> {
            Done(stringResource(R.string.backup_saved))
        }

        is BackupProgress.Interrupted -> {
            Notice(stringResource(R.string.share_interrupted))
        }

        is BackupProgress.LockMissing -> {
            Notice(stringResource(R.string.backup_no_lock))
        }

        is BackupProgress.Failed -> {
            Problem(progress.error) { if (it == SuggestedAction.RETRY) onSave() }
        }
    }
}
