package org.pawtrace.feature.provisioning.access

import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.component.PinAnswer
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
        /** The user wants to see it. */
        val pin: PinAnswer? = null,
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

    data object AskBluetoothClicked : CollarAccessUiEvent

    /** With a PIN of its own while it is on. */
    data class BluetoothChosen(
        val isOn: Boolean,
    ) : CollarAccessUiEvent

    data class PinAsked(
        /** The phone knows that its owner asks. If not, it is because it has no lock. */
        val isOwner: Boolean,
    ) : CollarAccessUiEvent

    data object PinHidden : CollarAccessUiEvent
}
