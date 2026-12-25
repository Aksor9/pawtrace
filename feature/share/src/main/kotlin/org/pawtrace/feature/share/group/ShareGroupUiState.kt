package org.pawtrace.feature.share.group

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.feature.share.qr.QrCode

/** What the user gives so that another phone sees the same animals (RF-EXP-02). */
sealed interface ShareGroupUiState {
    data object Loading : ShareGroupUiState

    /** The phone can not read its secrets. */
    data class Failed(
        val error: AppError,
    ) : ShareGroupUiState

    /** Without a private channel, there is no group. */
    data object NoChannel : ShareGroupUiState

    data class Ready(
        val channel: String,
        val animals: Int,
        /** Empty for a group that anyone can open. */
        val password: Secret = Secret(""),
        val progress: SharingProgress = SharingProgress.None,
    ) : ShareGroupUiState
}

sealed interface SharingProgress {
    data object None : SharingProgress

    /** With a password, it takes a while. */
    data object Working : SharingProgress

    /** Only while the owner of the phone shows it. */
    class Code internal constructor(
        internal val code: QrCode,
    ) : SharingProgress

    /** So many animals that no camera would read the code. */
    data object TooBig : SharingProgress

    data object Saved : SharingProgress

    data class Failed(
        val error: AppError,
    ) : SharingProgress

    /** Android closed the app while the user chose the file, and the app has forgotten the password. */
    data object Interrupted : SharingProgress

    /** Without a lock in the phone, the app can not know who shares it. */
    data object LockMissing : SharingProgress
}

sealed interface ShareGroupUiEvent {
    data object RetryClicked : ShareGroupUiEvent

    data class PasswordChanged(
        val password: Secret,
    ) : ShareGroupUiEvent

    /** The phone knows that who asks for the code is its owner. */
    data object CodeAllowed : ShareGroupUiEvent

    data object CodeHidden : ShareGroupUiEvent

    data object LockMissing : ShareGroupUiEvent

    /** The owner of the phone is choosing where. */
    data object FileAsked : ShareGroupUiEvent

    /** Where the owner of the phone wants the file. */
    data class FileChosen(
        val address: String,
    ) : ShareGroupUiEvent
}
