package org.pawtrace.feature.provisioning.group

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret

/** The private channel that the nodes of the group share. */
sealed interface GroupChannelUiState {
    data object Loading : GroupChannelUiState

    /** The phone can not read its secrets. */
    data class Failed(
        val error: AppError,
    ) : GroupChannelUiState

    /** There is none yet, or the user wants another one. */
    data class New(
        val name: String,
        val isNameValid: Boolean,
        /** The name of the private channel that the connected node already has. */
        val channelOfNode: String? = null,
        /** The one that this one would replace. */
        val current: GroupChannel? = null,
        val error: AppError? = null,
    ) : GroupChannelUiState

    data class Ready(
        val name: String,
        /** Only while the owner of the phone looks at it. */
        val visibleKey: Secret? = null,
        /** Without a lock in the phone, the app can not know who asks for the key. */
        val isLockMissing: Boolean = false,
    ) : GroupChannelUiState
}

sealed interface GroupChannelUiEvent {
    data object RetryClicked : GroupChannelUiEvent

    data class NameChanged(
        val name: String,
    ) : GroupChannelUiEvent

    data object CreateClicked : GroupChannelUiEvent

    data object UseThatOfNodeClicked : GroupChannelUiEvent

    /** Another channel instead of the one that there is. */
    data object ReplaceClicked : GroupChannelUiEvent

    data object ReplaceCancelled : GroupChannelUiEvent

    /** The phone knows that who asks for the key is its owner. */
    data object OwnerConfirmed : GroupChannelUiEvent

    data object LockMissing : GroupChannelUiEvent

    data object KeyHidden : GroupChannelUiEvent
}
