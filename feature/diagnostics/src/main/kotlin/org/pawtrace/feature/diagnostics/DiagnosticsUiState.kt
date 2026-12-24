package org.pawtrace.feature.diagnostics

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import java.io.OutputStream

data class DiagnosticsUiState(
    val isLoading: Boolean = true,
    /** The demo has no radio to listen to. */
    val isDemo: Boolean = false,
    /** Without one there is nothing to capture. */
    val hasGateway: Boolean = false,
    val capture: CaptureState = CaptureState(),
    /** The user has it in a file. */
    val isSaved: Boolean = false,
    val error: AppError? = null,
    /** Those that the user does not want in the lists (RF-NOD-03). */
    val hiddenNodes: List<Node> = emptyList(),
)

sealed interface DiagnosticsUiEvent {
    data object StartClicked : DiagnosticsUiEvent

    data object StopClicked : DiagnosticsUiEvent

    /** [open] gives the file that the user chose, or null if it can not be written. */
    data class FileChosen(
        val open: () -> OutputStream?,
    ) : DiagnosticsUiEvent

    data class ShowNodeClicked(
        val num: NodeNum,
    ) : DiagnosticsUiEvent

    data object ErrorDismissed : DiagnosticsUiEvent
}
