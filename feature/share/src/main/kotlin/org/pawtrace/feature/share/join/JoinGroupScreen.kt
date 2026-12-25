package org.pawtrace.feature.share.join

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.feature.share.Busy
import org.pawtrace.feature.share.Done
import org.pawtrace.feature.share.Page
import org.pawtrace.feature.share.R
import org.pawtrace.feature.share.join.JoinGroupUiState.Joined
import org.pawtrace.feature.share.join.JoinGroupUiState.Locked
import org.pawtrace.feature.share.join.JoinGroupUiState.Review
import org.pawtrace.feature.share.join.JoinGroupUiState.Start
import org.pawtrace.feature.share.qr.QrScanner

/** @param camera what the camera sees. A test can put something else in its place. */
@Composable
internal fun JoinGroupScreen(
    state: JoinGroupUiState,
    actions: JoinGroupActions,
    modifier: Modifier = Modifier,
    camera: @Composable (Modifier) -> Unit = { Camera(actions.onEvent, it) },
) = Column(modifier) {
    val isFirst = state is Joined || (state is Start && !state.isScanning)
    val cancel = { actions.onEvent(JoinGroupUiEvent.Cancelled) }
    BackHandler(enabled = !isFirst, onBack = cancel)
    TitleBar(stringResource(R.string.join_group), onBack = if (isFirst) actions.links.onBack else cancel)
    when (state) {
        is Start -> {
            if (state.isScanning) {
                Scanning(
                    state,
                    actions.onOpenFile,
                    camera,
                )
            } else {
                Page { Start(state, actions) }
            }
        }

        is Locked -> {
            Page { Locked(state, actions.onEvent) }
        }

        is Review -> {
            Page { Review(state, actions) }
        }

        is Joined -> {
            Page { Joined(state, actions.links) }
        }
    }
}

@Composable
private fun Camera(
    onEvent: (JoinGroupUiEvent) -> Unit,
    modifier: Modifier,
) = QrScanner(
    onRead = { onEvent(JoinGroupUiEvent.CodeSeen(Secret(it))) },
    onFailed = { onEvent(JoinGroupUiEvent.CameraFailed) },
    modifier,
)

@Composable
private fun Start(
    state: Start,
    actions: JoinGroupActions,
) {
    Text(stringResource(R.string.join_group_why))
    Text(stringResource(R.string.join_group_where))
    if (state.isReading) Busy(stringResource(R.string.join_group_reading))
    state.error?.let { error ->
        // With both of them, the way out is to try the camera again.
        Problem(error) { if (it == SuggestedAction.ALLOW_CAMERA || it == SuggestedAction.RETRY) actions.onScan() }
    }
    ActionButtonLarge(
        stringResource(R.string.join_group_scan),
        actions.onScan,
        Modifier.fillMaxWidth(),
        enabled = !state.isReading,
    )
    SecondaryActionLarge(
        stringResource(R.string.join_group_open_file),
        actions.onOpenFile,
        Modifier.fillMaxWidth(),
        enabled = !state.isReading,
    )
    Text(stringResource(R.string.join_group_meshtastic))
}

@Composable
private fun ColumnScope.Scanning(
    state: Start,
    onOpenFile: () -> Unit,
    camera: @Composable (Modifier) -> Unit,
) {
    Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) { camera(Modifier.fillMaxSize()) }
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
        val text = state.error?.message ?: R.string.join_group_point
        Text(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        SecondaryActionLarge(stringResource(R.string.join_group_open_file), onOpenFile, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Locked(
    state: Locked,
    onEvent: (JoinGroupUiEvent) -> Unit,
) {
    val open = { onEvent(JoinGroupUiEvent.PasswordConfirmed) }
    val canOpen = state.password.revealText().isNotEmpty() && !state.isOpening
    Text(stringResource(R.string.join_group_locked))
    OutlinedTextField(
        state.password.revealText(),
        { onEvent(JoinGroupUiEvent.PasswordChanged(Secret(it))) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.join_group_password)) },
        supportingText = { state.error?.let { Text(stringResource(it.message)) } },
        isError = state.error != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions { if (canOpen) open() },
        singleLine = true,
    )
    if (state.isOpening) Busy(stringResource(R.string.join_group_reading))
    ActionButtonLarge(stringResource(R.string.join_group_open), open, Modifier.fillMaxWidth(), enabled = canOpen)
}

@Composable
private fun Joined(
    state: Joined,
    links: JoinGroupLinks,
) {
    Done(stringResource(R.string.join_group_done, state.channel))
    val finish = stringResource(R.string.join_group_finish)
    if (state.needsNode) {
        Text(stringResource(R.string.join_group_next))
        ActionButtonLarge(stringResource(R.string.join_group_set_up), links.onOpenSetup, Modifier.fillMaxWidth())
        SecondaryActionLarge(finish, links.onBack, Modifier.fillMaxWidth())
    } else {
        ActionButtonLarge(finish, links.onBack, Modifier.fillMaxWidth())
    }
}
