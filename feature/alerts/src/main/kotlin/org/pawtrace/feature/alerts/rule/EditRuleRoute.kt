package org.pawtrace.feature.alerts.rule

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.RuleId
import org.pawtrace.feature.alerts.R

/**
 * @param id the rule to edit, or `null` for a new one.
 * @param onClose goes back to where the user was.
 */
@Composable
fun EditRuleRoute(
    id: RuleId?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditRuleViewModel =
        hiltViewModel<EditRuleViewModel, EditRuleViewModel.Factory> { it.create(id?.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    var question by remember { mutableStateOf<Question?>(null) }
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }

    val isChanged = (state as? EditRuleUiState.Form)?.isChanged == true
    val leave = { if (isChanged) question = Question.DISCARD else onClose() }
    BackHandler(enabled = isChanged, onBack = leave)
    EditRuleScreen(state, viewModel::onEvent, leave, onDelete = { question = Question.DELETE }, modifier)
    question?.let { open ->
        QuestionDialog(open, onClose = { question = null }) {
            if (open == Question.DELETE) viewModel.onEvent(EditRuleUiEvent.DeleteConfirmed) else onClose()
        }
    }
}

/** What can not be undone. */
private enum class Question(
    @param:StringRes val text: Int,
    @param:StringRes val yes: Int,
    @param:StringRes val no: Int,
) {
    DISCARD(R.string.rule_discard_text, R.string.rule_discard, R.string.rule_keep_editing),
    DELETE(R.string.rule_delete_text, R.string.rule_delete, R.string.rule_keep),
}

@Composable
private fun QuestionDialog(
    question: Question,
    onClose: () -> Unit,
    onYes: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    text = { Text(stringResource(question.text)) },
    confirmButton = {
        DialogButton(question.yes) {
            onClose()
            onYes()
        }
    },
    dismissButton = { DialogButton(question.no, onClose) },
)

@Composable
private fun DialogButton(
    @StringRes text: Int,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) { Text(stringResource(text)) }
