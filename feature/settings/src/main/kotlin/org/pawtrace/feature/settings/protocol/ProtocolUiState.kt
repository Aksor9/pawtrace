package org.pawtrace.feature.settings.protocol

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.protocol.toFields

sealed interface ProtocolUiState {
    data object Loading : ProtocolUiState

    @Immutable
    data class Content(
        /** What the user has chosen. */
        val profile: ProtocolProfile,
        /** The app still works with other values. */
        val isForNextStart: Boolean = false,
        val progress: ProtocolProgress = ProtocolProgress.None,
    ) : ProtocolUiState {
        val fields: List<ProfileField>
            get() {
                val usual = DefaultProtocolProfile.value.toFields()
                return profile.toFields().map { (name, text) -> ProfileField(name, text, usual.getValue(name)) }
            }
    }
}

/** A value of the profile, as the user writes it. */
data class ProfileField(
    val name: String,
    val text: String,
    val default: String,
) {
    val isChanged: Boolean get() = text != default
}

sealed interface ProtocolProgress {
    data object None : ProtocolProgress

    data object Saved : ProtocolProgress

    /** @property request what failed, to try it again. */
    data class Failed(
        val error: AppError,
        val request: ProtocolUiEvent,
    ) : ProtocolProgress
}

sealed interface ProtocolUiEvent {
    data class Changed(
        val name: String,
        val text: String,
    ) : ProtocolUiEvent

    /** Where to save the profile. */
    data class FileChosen(
        val address: String,
    ) : ProtocolUiEvent

    /** Another profile, to use it. */
    data class FilePicked(
        val address: String,
    ) : ProtocolUiEvent

    data object ResetConfirmed : ProtocolUiEvent
}
