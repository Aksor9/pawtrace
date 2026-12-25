package org.pawtrace.feature.share.restore

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.feature.share.Unlocking
import kotlin.time.Instant

/** From the file of a backup to a phone that works as the other one (RF-EXP-03). */
sealed interface RestoreUiState {
    data object Loading : RestoreUiState

    /** The demo has its own animals, and it would lose them. */
    data object Demo : RestoreUiState

    data class Start(
        val isReading: Boolean = false,
        /** About the last file. */
        val error: AppError? = null,
    ) : RestoreUiState

    data class Locked(
        val unlocking: Unlocking = Unlocking(),
    ) : RestoreUiState

    /** Nothing has changed yet. */
    data class Review(
        val summary: BackupSummary,
        val isRestoring: Boolean = false,
        val error: AppError? = null,
    ) : RestoreUiState

    data object Restored : RestoreUiState
}

/** What there is in a backup, so that the user knows that it is the one that they want. */
data class BackupSummary(
    val createdAt: Instant,
    val now: Instant,
    val animals: Int,
    /** How many of them this phone already has. */
    val knownAnimals: Int = 0,
    val gateways: Int = 0,
    val alerts: Int = 0,
    val zones: Int = 0,
    val markers: Int = 0,
    val mapSources: Int = 0,
    val history: HistorySummary? = null,
    /** `null` without a password, or if there was none. */
    val channel: String? = null,
    /** The one that this phone loses. */
    val replacedChannel: String? = null,
)

data class HistorySummary(
    val outings: Int,
    val positions: Int,
)

sealed interface RestoreUiEvent {
    data class FileChosen(
        val address: String,
    ) : RestoreUiEvent

    data class PasswordChanged(
        val password: Secret,
    ) : RestoreUiEvent

    data object PasswordConfirmed : RestoreUiEvent

    data object RestoreClicked : RestoreUiEvent

    /** Back to the beginning, without changing anything. */
    data object Cancelled : RestoreUiEvent
}
