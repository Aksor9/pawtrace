package org.pawtrace.feature.provisioning.collar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ConnectionChip
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SearchActions
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.nearbyNodes
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.feature.provisioning.Busy
import org.pawtrace.feature.provisioning.R
import org.pawtrace.core.designsystem.R as DesignR

/**
 * @param onSolve does what an error suggests and then searches again.
 */
@Composable
internal fun CollarSetupScreen(
    state: CollarSetupUiState,
    onEvent: (CollarSetupUiEvent) -> Unit,
    onSolve: (SuggestedAction) -> Unit,
    links: CollarSetupLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    var isLeaving by remember { mutableStateOf(false) }
    val onBack: () -> Unit = {
        when (state) {
            is CollarSetupUiState.Connecting, is CollarSetupUiState.Review -> onEvent(CollarSetupUiEvent.CancelClicked)

            // The collar would stay with half of the changes. It is only a moment.
            is CollarSetupUiState.Working -> isLeaving = state.step != WorkStep.WRITING

            else -> links.onBack()
        }
    }
    BackHandler(enabled = state.isWithCollar, onBack = onBack)
    TitleBar(stringResource(R.string.collar), onBack = onBack)
    when (state) {
        is CollarSetupUiState.Loading -> SkeletonList()
        is CollarSetupUiState.Blocked -> Blocked(state.reason, onRetry = { onEvent(CollarSetupUiEvent.Shown) }, links)
        is CollarSetupUiState.Search -> Search(state, onEvent, onSolve)
        is CollarSetupUiState.Connecting -> Page { Connecting(state) { onEvent(CollarSetupUiEvent.CancelClicked) } }
        is CollarSetupUiState.Review -> Review(state, onEvent)
        is CollarSetupUiState.Working -> Page { Working(state.step) }
        is CollarSetupUiState.Checking -> Page { Check(state, onEvent, links) }
    }
    if (isLeaving && state is CollarSetupUiState.Working) {
        QuestionDialog(
            R.string.collar_leave_text,
            yes = R.string.collar_leave_yes,
            no = R.string.collar_leave_no,
            onClose = { isLeaving = false },
            onYes = links.onBack,
        )
    }
}

/** Going back means something else than leaving. */
private val CollarSetupUiState.isWithCollar: Boolean
    get() =
        this is CollarSetupUiState.Connecting ||
            this is CollarSetupUiState.Review ||
            this is CollarSetupUiState.Working

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
        content = content,
    )

@Composable
private fun Search(
    state: CollarSetupUiState.Search,
    onEvent: (CollarSetupUiEvent) -> Unit,
    onSolve: (SuggestedAction) -> Unit,
) = LazyColumn(contentPadding = PaddingValues(vertical = Spacing.Medium)) {
    item("help") {
        Column(Modifier.padding(horizontal = Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
            Text(stringResource(R.string.collar_ready))
            Text(
                stringResource(R.string.collar_ready_reset),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.failure?.let { Notice(stringResource(it.message), isNews = true) }
        }
    }
    nearbyNodes(
        state.nodes,
        SearchActions(
            onStart = { onEvent(CollarSetupUiEvent.SearchClicked) },
            onStop = { onEvent(CollarSetupUiEvent.StopSearchClicked) },
            onSolve = onSolve,
            onChoose = { node, name -> onEvent(CollarSetupUiEvent.NodeChosen(node, name)) },
        ),
    )
}

@Composable
private fun Connecting(
    state: CollarSetupUiState.Connecting,
    onCancel: () -> Unit,
) {
    Text(state.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    ConnectionChip(state.connection)
    val needsPin = state.connection is ConnectionState.Bonding
    Text(stringResource(if (needsPin) DesignR.string.node_pin_help else R.string.collar_connecting))
    SecondaryActionLarge(stringResource(R.string.collar_cancel), onCancel, Modifier.fillMaxWidth())
}

@Composable
private fun Working(step: WorkStep) =
    Busy(
        stringResource(
            when (step) {
                WorkStep.WRITING -> R.string.setup_writing
                WorkStep.RESTARTING -> R.string.collar_restarting
                WorkStep.RETURNING -> R.string.collar_returning
            },
        ),
    )
