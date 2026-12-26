package org.pawtrace.feature.provisioning.group

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.phone.NoScreenshots
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.feature.provisioning.R
import org.pawtrace.feature.provisioning.group.GroupChannelUiState.New
import org.pawtrace.feature.provisioning.group.GroupChannelUiState.Ready
import kotlin.io.encoding.Base64

@Composable
internal fun GroupChannelScreen(
    state: GroupChannelUiState,
    onEvent: (GroupChannelUiEvent) -> Unit,
    onShowKey: () -> Unit,
    links: GroupChannelLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val isReplacing = state is New && state.current != null
    val onBack = if (isReplacing) ({ onEvent(GroupChannelUiEvent.ReplaceCancelled) }) else links.onBack
    TitleBar(stringResource(R.string.group), onBack = onBack)
    when (state) {
        is GroupChannelUiState.Loading -> SkeletonList()
        is GroupChannelUiState.Failed -> ErrorState(state.error, { onEvent(GroupChannelUiEvent.RetryClicked) })
        is New -> Page { NewChannel(state, onEvent, links.onJoin) }
        is Ready -> Page { Channel(state, onEvent, onShowKey, links) }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
        content = content,
    )

@Composable
private fun NewChannel(
    state: New,
    onEvent: (GroupChannelUiEvent) -> Unit,
    onJoin: () -> Unit,
) {
    Text(stringResource(R.string.group_why))
    if (state.current != null) Notice(stringResource(R.string.group_replace_warning, state.current.name))
    state.channelOfNode?.let { name ->
        Text(
            stringResource(R.string.group_of_node, name),
            Modifier.semantics {
                heading()
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.group_of_node_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
        WideButton(R.string.group_use_it) { onEvent(GroupChannelUiEvent.UseThatOfNodeClicked) }
    }
    OutlinedTextField(
        state.name,
        { onEvent(GroupChannelUiEvent.NameChanged(it)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.group_name)) },
        supportingText = { Text(stringResource(state.nameHelp)) },
        isError = state.isNameTooLong,
        singleLine = true,
    )
    state.error?.let { Notice(stringResource(it.message), isNews = true) }
    ActionButtonLarge(
        stringResource(R.string.group_create),
        { onEvent(GroupChannelUiEvent.CreateClicked) },
        enabled = state.isNameValid,
    )
    Text(stringResource(R.string.group_join_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    WideButton(R.string.group_join, onJoin)
}

private val New.isNameTooLong: Boolean get() = !isNameValid && name.isNotBlank()

private val New.nameHelp: Int get() = if (isNameTooLong) R.string.group_name_too_long else R.string.group_name_help

@Composable
private fun Channel(
    state: Ready,
    onEvent: (GroupChannelUiEvent) -> Unit,
    onShowKey: () -> Unit,
    links: GroupChannelLinks,
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    Text(state.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.group_ready))
    ActionButtonLarge(stringResource(R.string.group_write), links.onOpenSetup)
    WideButton(R.string.group_share, links.onShare)
    WideButton(R.string.group_join, links.onJoin)
    state.error?.let { Notice(stringResource(it.message), isNews = true) }
    Network(state.networkMode) { onEvent(GroupChannelUiEvent.NetworkModeChosen(it)) }
    Key(state, onEvent, onShowKey)
    TextButton({ isAsking = true }, Modifier.heightIn(min = TouchTarget.Critical)) {
        Text(
            stringResource(R.string.group_replace),
            Modifier.semantics {
                heading()
            },
            style = MaterialTheme.typography.titleMedium,
        )
    }
    if (isAsking) {
        QuestionDialog(
            R.string.group_replace_text,
            yes = R.string.group_replace_yes,
            no = R.string.group_replace_no,
            onClose = { isAsking = false },
        ) { onEvent(GroupChannelUiEvent.ReplaceClicked) }
    }
}

/** RF-PRV-09: it is for the whole group, as the channel. */
@Composable
private fun Network(
    chosen: NetworkMode,
    onChoose: (NetworkMode) -> Unit,
) = Column {
    Text(
        stringResource(R.string.network_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    Column(Modifier.selectableGroup()) {
        NetworkMode.entries.forEach { mode ->
            ChoiceRow(stringResource(mode.title), isChosen = mode == chosen, stringResource(mode.help)) {
                onChoose(mode)
            }
        }
    }
    Text(stringResource(R.string.network_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val NetworkMode.title: Int
    get() =
        when (this) {
            NetworkMode.SHARED -> R.string.network_shared
            NetworkMode.ISOLATED -> R.string.network_isolated
        }

private val NetworkMode.help: Int
    get() =
        when (this) {
            NetworkMode.SHARED -> R.string.network_shared_help
            NetworkMode.ISOLATED -> R.string.network_isolated_help
        }

@Composable
private fun Key(
    state: Ready,
    onEvent: (GroupChannelUiEvent) -> Unit,
    onShowKey: () -> Unit,
) {
    if (state.isLockMissing) Notice(stringResource(R.string.group_no_lock))
    if (state.visibleKey == null) {
        WideButton(R.string.group_show_key, onShowKey)
    } else {
        NoScreenshots()
        Text(
            stringResource(R.string.group_key),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        KeyText(state.visibleKey)
        Notice(stringResource(R.string.group_key_warning))
        WideButton(R.string.group_hide_key) { onEvent(GroupChannelUiEvent.KeyHidden) }
    }
}

/** It is what the other apps of Meshtastic ask for. It can not be copied, because every app reads the clipboard. */
@Composable
private fun KeyText(key: Secret) =
    DisableSelection {
        Text(
            Base64.encode(key.reveal()),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.titleLarge,
        )
    }

@Composable
private fun WideButton(
    @StringRes text: Int,
    onClick: () -> Unit,
) = OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
}
