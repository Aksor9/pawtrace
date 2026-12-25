package org.pawtrace.feature.outings.summary

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.outing.OutingSummary
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.route.OutingMap
import kotlin.time.Duration
import kotlin.time.Instant

sealed interface SummaryUiState {
    data object Loading : SummaryUiState

    @Immutable
    data class Content(
        val summary: OutingSummary,
        val now: Instant,
        /** Its routes come later, because there are many more positions than numbers. */
        val map: OutingMap = OutingMap(),
        val units: Units = Units.METRIC,
        val error: AppError? = null,
    ) : SummaryUiState {
        /** The summary only changes with what arrives, but time never stops. */
        val duration: Duration
            get() = if (summary.outing.isActive) now - summary.outing.startedAt else summary.duration
    }
}

sealed interface SummaryUiEvent {
    /** The user is sure. */
    data object DeleteConfirmed : SummaryUiEvent
}

sealed interface SummaryUiEffect {
    /** The outing does not exist any more. */
    data object Close : SummaryUiEffect
}
