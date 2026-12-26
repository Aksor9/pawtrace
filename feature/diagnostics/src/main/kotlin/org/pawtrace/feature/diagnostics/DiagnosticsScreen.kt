package org.pawtrace.feature.diagnostics

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.model.Node

@Composable
internal fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onEvent: (DiagnosticsUiEvent) -> Unit,
    onSave: () -> Unit,
    links: DiagnosticsLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.diagnostics_title), onBack = links.onBack)
    if (state.isLoading) {
        SkeletonList()
    } else {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Entry(R.string.help, R.string.help_text, R.string.report_title, links.onOpenReport)
            if (!state.isDemo) {
                Entry(R.string.packets_title, R.string.packets_text, R.string.packets_open, links.onOpenPackets)
            }
            Entry(R.string.range_test, R.string.range_test_text, R.string.range_test_open, links.onOpenRange)
            when {
                state.isDemo -> {
                    EmptyState(
                        stringResource(R.string.diagnostics_demo),
                        stringResource(R.string.diagnostics_demo_text),
                    )
                }

                !state.hasGateway -> {
                    EmptyState(stringResource(R.string.no_gateway), stringResource(R.string.no_gateway_text))
                }

                else -> {
                    Capture(state, onEvent, onSave)
                }
            }
            if (state.hiddenNodes.isNotEmpty()) HiddenNodes(state.hiddenNodes, onEvent)
        }
    }
}

/** Another screen, with what it is for. */
@Composable
private fun Entry(
    @StringRes title: Int,
    @StringRes text: Int,
    @StringRes action: Int,
    onOpen: () -> Unit,
) = Column(Modifier.fillMaxWidth().padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
    Title(title)
    Text(stringResource(text))
    SecondaryActionLarge(stringResource(action), onOpen, Modifier.fillMaxWidth())
}

@Composable
private fun Capture(
    state: DiagnosticsUiState,
    onEvent: (DiagnosticsUiEvent) -> Unit,
    onSave: () -> Unit,
) = Column(
    Modifier.fillMaxWidth().padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
) {
    Title(R.string.capture)
    Text(stringResource(R.string.capture_text))
    Text(stringResource(R.string.capture_privacy))
    val capture = state.capture
    val isRunning = capture.phase != CapturePhase.STOPPED
    if (isRunning || capture.messages > 0) {
        // It changes with each message, so a screen reader that said it would never be quiet.
        Text(capture.summary(), style = MaterialTheme.typography.titleMedium)
    }
    if (isRunning) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        ActionButtonLarge(
            stringResource(R.string.stop),
            { onEvent(DiagnosticsUiEvent.StopClicked) },
            Modifier.fillMaxWidth(),
        )
    } else {
        Finished(state, onEvent, onSave)
    }
}

/** There can be a capture to save, or none yet. */
@Composable
private fun Finished(
    state: DiagnosticsUiState,
    onEvent: (DiagnosticsUiEvent) -> Unit,
    onSave: () -> Unit,
) {
    val start = { onEvent(DiagnosticsUiEvent.StartClicked) }
    if (state.capture.messages == 0) {
        ActionButtonLarge(stringResource(R.string.start), start, Modifier.fillMaxWidth())
    } else {
        val news = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        state.error?.let { Text(stringResource(it.message), news, color = MaterialTheme.colorScheme.error) }
        if (state.isSaved) Text(stringResource(R.string.saved), news)
        ActionButtonLarge(stringResource(R.string.save), onSave, Modifier.fillMaxWidth())
        OutlinedButton(start, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.start_again))
        }
    }
}

@Composable
private fun CaptureState.summary(): String =
    when (phase) {
        CapturePhase.WAITING -> stringResource(R.string.waiting)
        CapturePhase.RUNNING -> pluralStringResource(R.plurals.running, messages, messages)
        CapturePhase.STOPPED -> pluralStringResource(R.plurals.finished, messages, messages)
    }

/** The only place where the user can see them again (RF-NOD-03). */
@Composable
private fun HiddenNodes(
    nodes: List<Node>,
    onEvent: (DiagnosticsUiEvent) -> Unit,
) = Column(Modifier.fillMaxWidth().padding(Spacing.Medium)) {
    Title(R.string.hidden_nodes)
    nodes.forEach { node ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical),
            Arrangement.spacedBy(Spacing.Medium),
            Alignment.CenterVertically,
        ) {
            Text(node.displayName, Modifier.weight(1f))
            val description = stringResource(R.string.show_node_description, node.displayName)
            TextButton(
                { onEvent(DiagnosticsUiEvent.ShowNodeClicked(node.num)) },
                Modifier.heightIn(min = TouchTarget.Minimum).semantics { contentDescription = description },
            ) { Text(stringResource(R.string.show_node)) }
        }
    }
}

@Composable
private fun Title(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)
