package org.pawtrace.feature.provisioning.group

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.NodeSetup
import javax.inject.Inject

/** Creates the private channel of the group and shows its key to the owner of the phone (RF-PRV-04). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GroupChannelViewModel
    @Inject
    constructor(
        mesh: MeshGateway,
        private val channels: GroupChannels,
        private val setup: NodeSetup,
    ) : ViewModel() {
        private val work = MutableStateFlow(Work())
        private val attempts = MutableStateFlow(0)

        val state: StateFlow<GroupChannelUiState> =
            combine(attempts.flatMapLatest { channels.channel }, work, ::stateOf)
                .stateIn(viewModelScope, SharingStarted.Eagerly, GroupChannelUiState.Loading)

        init {
            viewModelScope.launch {
                mesh.connectionState
                    .map { it is ConnectionState.Ready }
                    .distinctUntilChanged()
                    .collect(::lookAtNode)
            }
        }

        fun onEvent(event: GroupChannelUiEvent) {
            when (event) {
                is GroupChannelUiEvent.RetryClicked -> {
                    attempts.update { it + 1 }
                }

                is GroupChannelUiEvent.NameChanged -> {
                    work.update { it.copy(name = event.name, error = null) }
                }

                is GroupChannelUiEvent.CreateClicked -> {
                    save { channels.create(work.value.name) }
                }

                is GroupChannelUiEvent.UseThatOfNodeClicked -> {
                    work.value.ofNode?.let { save { channels.adopt(it) } }
                }

                is GroupChannelUiEvent.ReplaceClicked -> {
                    work.update { it.copy(isReplacing = true, isKeyVisible = false, name = "") }
                }

                is GroupChannelUiEvent.ReplaceCancelled -> {
                    work.update { it.copy(isReplacing = false, error = null) }
                }

                is GroupChannelUiEvent.OwnerConfirmed -> {
                    work.update { it.copy(isKeyVisible = true, isLockMissing = false) }
                }

                is GroupChannelUiEvent.LockMissing -> {
                    work.update { it.copy(isLockMissing = true) }
                }

                is GroupChannelUiEvent.KeyHidden -> {
                    work.update { it.copy(isKeyVisible = false) }
                }
            }
        }

        /** Whoever comes from another app has already set up the nodes. Without an answer, there is no offer. */
        private suspend fun lookAtNode(isConnected: Boolean) {
            val node = if (isConnected) setup.read() as? AppResult.Ok else null
            work.update { now ->
                now.copy(
                    ofNode =
                        node
                            ?.value
                            ?.configuration
                            ?.mainChannel
                            ?.takeUnless { it.isPublic },
                )
            }
        }

        private fun save(action: suspend () -> AppResult<GroupChannel>) {
            viewModelScope.launch {
                val result = action()
                if (result is AppResult.Ok) channels.channel.first { it == result }
                work.update { it.copy(isReplacing = result is AppResult.Err && it.isReplacing, error = result.failure) }
            }
        }

        private fun stateOf(
            stored: AppResult<GroupChannel?>,
            work: Work,
        ): GroupChannelUiState =
            when (stored) {
                is AppResult.Err -> {
                    GroupChannelUiState.Failed(stored.error)
                }

                is AppResult.Ok -> {
                    val channel = stored.value
                    if (channel == null || work.isReplacing) {
                        GroupChannelUiState.New(
                            work.name,
                            channels.isValidName(work.name),
                            work.ofNode?.takeUnless { channel?.isOf(it) == true }?.name,
                            channel,
                            work.error,
                        )
                    } else {
                        GroupChannelUiState.Ready(
                            channel.name,
                            channel.key.takeIf { work.isKeyVisible },
                            work.isLockMissing,
                        )
                    }
                }
            }

        private data class Work(
            val name: String = "",
            val ofNode: NodeChannel? = null,
            val isReplacing: Boolean = false,
            val isKeyVisible: Boolean = false,
            val isLockMissing: Boolean = false,
            val error: AppError? = null,
        )
    }

private val AppResult<*>.failure: AppError? get() = (this as? AppResult.Err)?.error
