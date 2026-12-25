package org.pawtrace.feature.settings.privacy

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.feature.settings.Heading
import org.pawtrace.feature.settings.Point
import org.pawtrace.feature.settings.PrivacyLinks
import org.pawtrace.feature.settings.R

@Composable
fun PrivacyRoute(
    links: PrivacyLinks,
    modifier: Modifier = Modifier,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PrivacyScreen(state, viewModel::onDeleteEverything, links, modifier)
}

@Composable
internal fun PrivacyScreen(
    state: PrivacyUiState,
    onDeleteEverything: () -> Unit,
    links: PrivacyLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.privacy_title), onBack = links.onBack)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
    ) {
        Text(stringResource(R.string.privacy_never))
        Heading(R.string.privacy_stored)
        Points(
            R.string.privacy_animals,
            R.string.privacy_you,
            R.string.privacy_others,
            R.string.privacy_keys,
            R.string.privacy_logs,
        )
        Text(stringResource(R.string.privacy_copies))
        SecondaryActionLarge(
            stringResource(R.string.privacy_choose_time),
            links.onChooseTime,
            Modifier.fillMaxWidth(),
        )
        Heading(R.string.privacy_leaves)
        Points(R.string.privacy_internet, R.string.privacy_radio, R.string.privacy_shared)
        Deletion(state, onDeleteEverything, links.onSaveBackup)
    }
}

@Composable
private fun Points(
    @StringRes vararg texts: Int,
) = texts.forEach { Point(stringResource(it)) }

@Composable
private fun Deletion(
    state: PrivacyUiState,
    onDeleteEverything: () -> Unit,
    onSaveBackup: () -> Unit,
) {
    Heading(R.string.privacy_delete)
    Text(stringResource(R.string.privacy_delete_text))
    Text(stringResource(R.string.privacy_delete_not))
    if (state.fastCollars > 0) {
        Warning(pluralStringResource(R.plurals.privacy_fast_collars, state.fastCollars, state.fastCollars))
    }
    SecondaryActionLarge(stringResource(R.string.privacy_backup), onSaveBackup, Modifier.fillMaxWidth())
    if (state.deletion is DeletionProgress.Failed) Problem(state.deletion.error) { onDeleteEverything() }
    var isAsking by rememberSaveable { mutableStateOf(false) }
    ActionButtonLarge(
        stringResource(R.string.privacy_delete),
        { isAsking = true },
        Modifier.fillMaxWidth(),
        urgent = true,
        enabled = state.deletion != DeletionProgress.Running,
    )
    if (isAsking) {
        QuestionDialog(
            R.string.privacy_delete_question,
            yes = R.string.privacy_delete,
            no = R.string.privacy_delete_no,
            onClose = { isAsking = false },
            onYes = onDeleteEverything,
        )
    }
}
