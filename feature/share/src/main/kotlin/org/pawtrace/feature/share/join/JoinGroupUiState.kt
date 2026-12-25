package org.pawtrace.feature.share.join

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.sharing.GroupReview

/** From the code or the file of another phone to having its group in this one (RF-EXP-04). */
sealed interface JoinGroupUiState {
    data class Start(
        /** The camera is on. */
        val isScanning: Boolean = false,
        val isReading: Boolean = false,
        /** About the last code or file. */
        val error: AppError? = null,
    ) : JoinGroupUiState

    /** It only opens with the password that the other person has chosen. */
    data class Locked(
        val password: Secret = Secret(""),
        val isOpening: Boolean = false,
        val error: AppError? = null,
    ) : JoinGroupUiState

    /** Nothing has changed yet. */
    data class Review(
        val review: GroupReview,
        val isSaving: Boolean = false,
        val error: AppError? = null,
    ) : JoinGroupUiState

    data class Joined(
        val channel: String,
        /** The node of the user does not have the channel or the radio of the group yet. */
        val needsNode: Boolean,
    ) : JoinGroupUiState
}

sealed interface JoinGroupUiEvent {
    /** The user wants to scan, after Android has asked for the camera. */
    data class ScanClicked(
        val isCameraAllowed: Boolean,
    ) : JoinGroupUiEvent

    data object CameraFailed : JoinGroupUiEvent

    data class CodeSeen(
        val text: Secret,
    ) : JoinGroupUiEvent

    data class FileChosen(
        val address: String,
    ) : JoinGroupUiEvent

    data class PasswordChanged(
        val password: Secret,
    ) : JoinGroupUiEvent

    data object PasswordConfirmed : JoinGroupUiEvent

    data object JoinClicked : JoinGroupUiEvent

    /** Back to the beginning, without changing anything. */
    data object Cancelled : JoinGroupUiEvent
}
