package org.pawtrace.feature.provisioning.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.commandText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.provisioning.Administrator
import org.pawtrace.core.domain.provisioning.CollarAccess
import org.pawtrace.core.model.PublicKey
import org.pawtrace.feature.provisioning.R

@Composable
internal fun CollarAccessScreen(
    state: CollarAccessUiState,
    onEvent: (CollarAccessUiEvent) -> Unit,
    onShowPin: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.access), onBack = onBack)
    when (state) {
        is CollarAccessUiState.Loading -> {
            SkeletonList()
        }

        is CollarAccessUiState.Ready -> {
            Page {
                Access(state, onEvent)
                Bluetooth(state, onEvent, onShowPin)
            }
        }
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
private fun Access(
    state: CollarAccessUiState.Ready,
    onEvent: (CollarAccessUiEvent) -> Unit,
) {
    val access = state.access
    Text(access.collar, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.access_help, access.limit))
    Text(ownerText(access))
    if (access.own == null) Notice(stringResource(R.string.access_not_connected))
    Request(state)
    state.error?.let { error -> Problem(error) { onEvent(CollarAccessUiEvent.AskClicked) } }
    access.administrators?.let { Administrators(access, it, onEvent) }
    access.saidAt?.let {
        Text(
            stringResource(R.string.access_said, LocalContext.current.momentText(it, state.now)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    OutlinedButton(
        { onEvent(CollarAccessUiEvent.AskClicked) },
        Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical),
        enabled = !access.isBusy,
    ) { Text(stringResource(R.string.access_ask), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun ownerText(access: CollarAccess): String {
    val owner = access.owner
    return when {
        owner == null -> stringResource(R.string.access_owner_unknown)
        owner.publicKey == access.own?.publicKey -> stringResource(R.string.access_owner_mine)
        else -> stringResource(R.string.access_owner_other, owner.name.long)
    }
}

/** What happens with the last order. If the collar did it, the list says so. */
@Composable
private fun Request(state: CollarAccessUiState.Ready) {
    val request = state.access.request?.takeIf { it.record.status != CommandStatus.ANSWERED } ?: return
    val text = LocalContext.current.commandText(request, state.now)
    // The answer can take minutes, so nothing moves meanwhile.
    if (state.access.isBusy) {
        val news = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        Text(text, news, style = MaterialTheme.typography.titleMedium)
    } else {
        Notice(text, isNews = true)
    }
    if (request.record.errorCode == AppError.NotAuthorized.code) Text(adviceText(state.access))
}

@Composable
private fun adviceText(access: CollarAccess): String {
    val owner = access.owner?.takeIf { it.publicKey != access.own?.publicKey }
    return if (owner == null) {
        stringResource(R.string.access_set_up_again)
    } else {
        stringResource(R.string.access_ask_owner, owner.name.long)
    }
}

@Composable
private fun Administrators(
    access: CollarAccess,
    administrators: List<Administrator>,
    onEvent: (CollarAccessUiEvent) -> Unit,
) {
    var leaving by remember { mutableStateOf<PublicKey?>(null) }
    var isAdding by remember { mutableStateOf(false) }
    administrators.forEach { administrator ->
        Place(
            administrator,
            onRemove = { leaving = administrator.key }.takeIf { access.canRemove(administrator) },
            access,
        )
    }
    repeat(access.limit - administrators.size) { Card(Modifier.fillMaxWidth()) { Free() } }
    if (access.canChange) {
        when {
            access.isFull -> {
                Text(stringResource(R.string.access_full))
            }

            access.candidates.isEmpty() -> {
                Text(stringResource(R.string.access_nobody))
            }

            else -> {
                ActionButtonLarge(
                    stringResource(R.string.access_add),
                    { isAdding = true },
                    Modifier.fillMaxWidth(),
                    enabled = !access.isBusy,
                )
            }
        }
    }
    leaving?.let { key ->
        QuestionDialog(
            R.string.access_remove_text,
            yes = R.string.access_remove,
            no = R.string.access_cancel,
            onClose = { leaving = null },
        ) { onEvent(CollarAccessUiEvent.RemoveConfirmed(key)) }
    }
    if (isAdding) {
        AddDialog(access.candidates, onClose = { isAdding = false }) { onEvent(CollarAccessUiEvent.AddConfirmed(it)) }
    }
}

@Composable
private fun Free() =
    Text(
        stringResource(R.string.access_free),
        Modifier.padding(Spacing.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

/** @param onRemove `null` if this phone can not do it. */
@Composable
private fun Place(
    administrator: Administrator,
    onRemove: (() -> Unit)?,
    access: CollarAccess,
) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        val name = administrator.name ?: stringResource(R.string.access_unknown)
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            if (administrator.isMine) Text(stringResource(R.string.access_mine))
            if (administrator.isOwner) Text(stringResource(R.string.access_owner))
            if (administrator.name == null) {
                Text(stringResource(R.string.access_key, administrator.key.base64.take(KEY_START)))
            }
        }
        if (onRemove != null) {
            val description = stringResource(R.string.access_remove_who, name)
            OutlinedButton(
                onRemove,
                Modifier.heightIn(min = TouchTarget.Critical).semantics { contentDescription = description },
                enabled = !access.isBusy,
            ) { Text(stringResource(R.string.access_remove)) }
        }
    }
}

/** Enough to tell one from another. */
private const val KEY_START = 8
