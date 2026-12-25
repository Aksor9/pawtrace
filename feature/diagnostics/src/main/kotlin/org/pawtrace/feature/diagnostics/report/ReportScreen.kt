package org.pawtrace.feature.diagnostics.report

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.phone.rememberFileChooser
import org.pawtrace.core.designsystem.phone.sendFile
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.feature.diagnostics.R
import kotlin.time.Instant

@Composable
fun ReportRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val choose = rememberFileChooser(REPORT_TYPE) { viewModel.onEvent(ReportUiEvent.FileChosen(it)) }
    val context = LocalContext.current
    val browser = LocalUriHandler.current
    val issues = stringResource(R.string.report_issues_url)
    val actions =
        ReportActions(
            onSave = { choose(REPORT_NAME) },
            onSend = { context.sendFile(it, REPORT_TYPE) },
            onOpenIssues = { browser.openUri(issues) },
        )
    ReportScreen(state, viewModel::onEvent, actions, onBack, modifier)
}

/** What happens out of the app. */
internal class ReportActions(
    val onSave: () -> Unit = {},
    val onSend: (address: String) -> Unit = {},
    val onOpenIssues: () -> Unit = {},
)

@Composable
internal fun ReportScreen(
    state: ReportUiState,
    onEvent: (ReportUiEvent) -> Unit,
    actions: ReportActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.report_title), onBack = onBack)
    // It can have thousands of lines.
    LazyColumn(Modifier.fillMaxSize()) {
        item { Explanation(state.failedAt) }
        item {
            SwitchRow(
                stringResource(R.string.report_places),
                state.withPlaces,
                stringResource(if (state.withPlaces) R.string.report_places_in else R.string.report_places_out),
            ) { onEvent(ReportUiEvent.PlacesChanged(it)) }
        }
        item { Exits(state, actions) }
        item { SectionTitle(R.string.report_content) }
        if (state.lines == null) {
            item { SkeletonList() }
        } else {
            items(state.lines) { Line(it) }
        }
    }
}

@Composable
private fun Explanation(failedAt: Instant?) =
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
        if (failedAt != null) {
            val context = LocalContext.current
            Warning(stringResource(R.string.report_failure, context.dayText(failedAt), context.timeText(failedAt)))
        }
        Text(stringResource(R.string.report_text))
        Text(stringResource(R.string.report_privacy))
    }

private fun Context.timeText(at: Instant) = momentText(at, at)

@Composable
private fun Exits(
    state: ReportUiState,
    actions: ReportActions,
) = Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
    val wide = Modifier.fillMaxWidth()
    ActionButtonLarge(stringResource(R.string.report_save), actions.onSave, wide, enabled = state.lines != null)
    when (val progress = state.progress) {
        is ReportProgress.None -> {}

        is ReportProgress.Saved -> {
            Done(stringResource(R.string.report_saved))
            SecondaryActionLarge(stringResource(R.string.report_send), { actions.onSend(progress.address) }, wide)
        }

        is ReportProgress.Failed -> {
            Problem(progress.error) { actions.onSave() }
        }
    }
    SecondaryActionLarge(stringResource(R.string.report_issues), actions.onOpenIssues, wide)
}

@Composable
private fun Line(text: String) =
    Text(
        text,
        Modifier.padding(horizontal = Spacing.Medium),
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall,
    )

private const val REPORT_TYPE = "text/plain"
private const val REPORT_NAME = "pawtrace-report.txt"
