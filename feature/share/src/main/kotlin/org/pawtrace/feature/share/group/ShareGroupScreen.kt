package org.pawtrace.feature.share.group

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.common.codec.PasswordCipher
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.phone.NoScreenshots
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.feature.share.Busy
import org.pawtrace.feature.share.Done
import org.pawtrace.feature.share.Page
import org.pawtrace.feature.share.R
import org.pawtrace.feature.share.group.ShareGroupUiState.Ready
import org.pawtrace.feature.share.qr.QrCode
import org.pawtrace.feature.share.qr.QrCodeImage

@Composable
internal fun ShareGroupScreen(
    state: ShareGroupUiState,
    actions: ShareGroupActions,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val code = ((state as? Ready)?.progress as? SharingProgress.Code)?.code
    val hideCode = { actions.onEvent(ShareGroupUiEvent.CodeHidden) }
    BackHandler(enabled = code != null, onBack = hideCode)
    TitleBar(stringResource(R.string.share_group), onBack = if (code == null) actions.onBack else hideCode)
    when (state) {
        is ShareGroupUiState.Loading -> SkeletonList()
        is ShareGroupUiState.Failed -> ErrorState(state.error, { actions.onEvent(ShareGroupUiEvent.RetryClicked) })
        is ShareGroupUiState.NoChannel -> NoChannel(actions.onOpenGroup)
        is Ready -> if (code == null) Choice(state, actions) else Code(state, code, hideCode)
    }
}

@Composable
private fun NoChannel(onOpenGroup: () -> Unit) =
    EmptyState(
        stringResource(R.string.share_group_empty),
        stringResource(R.string.share_group_empty_text),
    ) { ActionButtonLarge(stringResource(R.string.share_group_create), onOpenGroup) }

@Composable
private fun Choice(
    state: Ready,
    actions: ShareGroupActions,
) = Page {
    // The password is on the screen.
    NoScreenshots()
    val canShare = !state.isPasswordShort && state.progress !is SharingProgress.Working
    Text(state.channel, style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.share_group_why))
    Text(pluralStringResource(R.plurals.share_group_content, state.animals, state.animals))
    Notice(stringResource(R.string.share_group_warning))
    Password(state) { actions.onEvent(ShareGroupUiEvent.PasswordChanged(it)) }
    Progress(state.progress, actions)
    ActionButtonLarge(
        stringResource(R.string.share_group_show_code),
        actions.onShowCode,
        Modifier.fillMaxWidth(),
        enabled = canShare,
    )
    SecondaryActionLarge(
        stringResource(R.string.share_group_save_file),
        actions.onSaveFile,
        Modifier.fillMaxWidth(),
        enabled = canShare,
    )
}

/** The user has to tell it to somebody, so it can be read. */
@Composable
private fun Password(
    state: Ready,
    onChange: (Secret) -> Unit,
) = OutlinedTextField(
    state.password.revealText(),
    { onChange(Secret(it)) },
    Modifier.fillMaxWidth(),
    label = { Text(stringResource(R.string.share_group_password)) },
    supportingText = {
        Text(
            if (state.isPasswordShort) {
                stringResource(R.string.share_group_password_short, PasswordCipher.MIN_PASSWORD_LENGTH)
            } else {
                stringResource(R.string.share_group_password_help)
            },
        )
    },
    isError = state.isPasswordShort,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    singleLine = true,
)

@Composable
private fun Progress(
    progress: SharingProgress,
    actions: ShareGroupActions,
) {
    when (progress) {
        is SharingProgress.None, is SharingProgress.Code -> {}

        is SharingProgress.Working -> {
            Busy(stringResource(R.string.share_group_working))
        }

        is SharingProgress.TooBig -> {
            Notice(stringResource(R.string.share_group_too_big))
        }

        is SharingProgress.Saved -> {
            Done(stringResource(R.string.share_group_saved))
        }

        is SharingProgress.LockMissing -> {
            Notice(stringResource(R.string.share_group_no_lock))
        }

        is SharingProgress.Failed -> {
            Problem(progress.error) { if (it == SuggestedAction.RETRY) actions.onSaveFile() }
        }
    }
}

@Composable
private fun Code(
    state: Ready,
    code: QrCode,
    onHide: () -> Unit,
) = Page {
    NoScreenshots()
    QrCodeImage(code, stringResource(R.string.share_group_code, state.channel))
    Text(stringResource(R.string.share_group_how))
    if (state.password.revealText().isNotEmpty()) Text(stringResource(R.string.share_group_tell_password))
    Notice(stringResource(R.string.share_group_warning))
    SecondaryActionLarge(stringResource(R.string.share_group_hide_code), onHide, Modifier.fillMaxWidth())
}
