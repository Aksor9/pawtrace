package org.pawtrace.feature.provisioning.access

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.provisioning.CollarAccess
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

sealed interface CollarAccessUiState {
    data object Loading : CollarAccessUiState

    data class Ready(
        val access: CollarAccess,
        val now: Instant,
        /** The last order could not be stored, so it will not be sent. */
        val error: AppError? = null,
    ) : CollarAccessUiState
}

sealed interface CollarAccessUiEvent {
    data object AskClicked : CollarAccessUiEvent

    data class AddConfirmed(
        val key: PublicKey,
    ) : CollarAccessUiEvent

    data class RemoveConfirmed(
        val key: PublicKey,
    ) : CollarAccessUiEvent
}
