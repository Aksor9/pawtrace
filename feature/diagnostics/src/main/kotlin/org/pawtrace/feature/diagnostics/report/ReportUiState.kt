package org.pawtrace.feature.diagnostics.report

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import kotlin.time.Instant

/** What the user gives to those who can help, once they have read it (RF-DIA-02). */
@Immutable
data class ReportUiState(
    /** `null` while the app writes it. */
    val lines: List<String>? = null,
    val withPlaces: Boolean = false,
    /** When the app closed because of a failure, if the report has one. */
    val failedAt: Instant? = null,
    val progress: ReportProgress = ReportProgress.None,
)

sealed interface ReportProgress {
    data object None : ReportProgress

    data class Saved(
        val address: String,
    ) : ReportProgress

    data class Failed(
        val error: AppError,
    ) : ReportProgress
}

sealed interface ReportUiEvent {
    data class PlacesChanged(
        val withPlaces: Boolean,
    ) : ReportUiEvent

    /** Where the user wants the file. */
    data class FileChosen(
        val address: String,
    ) : ReportUiEvent
}
