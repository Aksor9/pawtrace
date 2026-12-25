package org.pawtrace.feature.outings.card

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.outing.OutingSummary
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.route.OutingMap
import kotlin.time.Instant

sealed interface CardUiState {
    data object Loading : CardUiState

    @Immutable
    data class Content(
        val summary: OutingSummary,
        val map: OutingMap,
        val units: Units = Units.METRIC,
        /** Only if the user says so: an image can get to anybody (RF-EST-11). */
        val showsPlace: Boolean = false,
        val progress: CardProgress = CardProgress.None,
    ) : CardUiState
}

sealed interface CardProgress {
    data object None : CardProgress

    data object Saving : CardProgress

    data class Saved(
        val address: String,
    ) : CardProgress

    /** Android closed the app while the user chose the file, and the image is lost. */
    data object Interrupted : CardProgress

    data class Failed(
        val error: AppError,
    ) : CardProgress
}

sealed interface CardUiEvent {
    data class PlaceChanged(
        val isShown: Boolean,
    ) : CardUiEvent

    /** @property image what the screen shows, as PNG. */
    class PictureTaken(
        val image: ByteArray,
    ) : CardUiEvent

    data class FileChosen(
        val address: String,
    ) : CardUiEvent
}

sealed interface CardUiEffect {
    /** The outing does not exist any more. */
    data object Close : CardUiEffect

    data class AskForFile(
        val name: String,
        val at: Instant,
    ) : CardUiEffect
}
