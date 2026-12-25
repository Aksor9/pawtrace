package org.pawtrace.feature.share.backup

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.Secret

/** What the user saves in case they lose the phone (RF-EXP-03). */
sealed interface BackupUiState {
    data object Loading : BackupUiState

    /** The animals of the demo are not of the user. */
    data object Demo : BackupUiState

    data class Ready(
        /** With the outings and the positions. */
        val withHistory: Boolean = true,
        /** Empty for a file that anyone can open, and that then has no keys. */
        val password: Secret = Secret(""),
        val progress: BackupProgress = BackupProgress.None,
    ) : BackupUiState
}

sealed interface BackupProgress {
    data object None : BackupProgress

    data object Working : BackupProgress

    data object Saved : BackupProgress

    /** Android closed the app while the user chose the file, and the app has forgotten the password. */
    data object Interrupted : BackupProgress

    /** Without a lock in the phone, the app can not know who takes the keys. */
    data object LockMissing : BackupProgress

    data class Failed(
        val error: AppError,
    ) : BackupProgress
}

sealed interface BackupUiEvent {
    data class HistorySwitched(
        val withHistory: Boolean,
    ) : BackupUiEvent

    data class PasswordChanged(
        val password: Secret,
    ) : BackupUiEvent

    data object LockMissing : BackupUiEvent

    /** The user is choosing where. */
    data object FileAsked : BackupUiEvent

    /** Where the user wants the file. */
    data class FileChosen(
        val address: String,
    ) : BackupUiEvent
}
