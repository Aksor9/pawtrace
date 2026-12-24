package org.pawtrace.feature.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState

@Composable
internal fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onEvent: (DiagnosticsUiEvent) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.diagnostics_title), onBack = onBack)
    when {
        state.isLoading -> {
            SkeletonList()
        }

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
}

@Composable
private fun Capture(
    state: DiagnosticsUiState,
    onEvent: (DiagnosticsUiEvent) -> Unit,
    onSave: () -> Unit,
) = Column(
    Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(Spacing.Medium),
    Arrangement.spacedBy(Spacing.Medium),
) {
    Text(
        stringResource(R.string.capture),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    Text(stringResource(R.string.capture_text))
    Text(stringResource(R.string.capture_privacy))
    val capture = state.capture
    val isRunning = capture.phase != CapturePhase.STOPPED
    if (isRunning || capture.messages > 0) {
        Text(
            capture.summary(),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
        )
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
        state.error?.let { Text(stringResource(it.message), color = MaterialTheme.colorScheme.error) }
        if (state.isSaved) Text(stringResource(R.string.saved))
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
