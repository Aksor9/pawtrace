package org.pawtrace.feature.share.export

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.export.TrackFormat
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Which positions go to a file, and of what kind (RF-EXP-01). */
sealed interface ExportTracksUiState {
    data object Loading : ExportTracksUiState

    /** There are no animals, or somebody has deleted the outing. */
    data object Empty : ExportTracksUiState

    data class Ready(
        /** `null` for everything that is stored about an animal. */
        val outing: String?,
        /** Those that can be chosen. */
        val animals: List<AnimalOption>,
        /** `null` for all of them. */
        val chosen: SubjectId?,
        val format: TrackFormat = TrackFormat.GPX,
        val progress: ExportProgress = ExportProgress.None,
        /** `null` for all the outing. */
        val part: ClosedRange<Instant>? = null,
    ) : ExportTracksUiState {
        /** Two files are easier to find than one with the whole life of all the animals. */
        val canChooseAll: Boolean get() = outing != null && animals.size > 1
    }
}

data class AnimalOption(
    val id: SubjectId,
    val name: String,
)

sealed interface ExportProgress {
    data object None : ExportProgress

    data object Working : ExportProgress

    /** There is not a single position. */
    data object Nothing : ExportProgress

    data object Saved : ExportProgress

    /** Android closed the app while the user chose the file, and the app has forgotten what goes in it. */
    data object Interrupted : ExportProgress

    data class Failed(
        val error: AppError,
    ) : ExportProgress
}

sealed interface ExportTracksUiEvent {
    /** @param animal `null` for all of them. */
    data class AnimalChosen(
        val animal: SubjectId?,
    ) : ExportTracksUiEvent

    data class FormatChosen(
        val format: TrackFormat,
    ) : ExportTracksUiEvent

    data object SaveClicked : ExportTracksUiEvent

    /** Where the user wants the file. */
    data class FileChosen(
        val address: String,
    ) : ExportTracksUiEvent
}

sealed interface ExportTracksUiEffect {
    /** There is something to save, so now the user says where. */
    data class AskForFile(
        val name: String,
        /** When the outing was, or now. */
        val at: Instant,
        val format: TrackFormat,
    ) : ExportTracksUiEffect
}
