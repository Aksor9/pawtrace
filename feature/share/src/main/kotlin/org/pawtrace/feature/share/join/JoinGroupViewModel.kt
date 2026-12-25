package org.pawtrace.feature.share.join

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.sharing.GroupImport
import org.pawtrace.core.domain.sharing.GroupReview
import org.pawtrace.core.domain.sharing.GroupSharing
import org.pawtrace.feature.share.Unlocking
import org.pawtrace.feature.share.join.JoinGroupUiState.Joined
import org.pawtrace.feature.share.join.JoinGroupUiState.Locked
import org.pawtrace.feature.share.join.JoinGroupUiState.Review
import org.pawtrace.feature.share.join.JoinGroupUiState.Start
import javax.inject.Inject

/** Takes the group of another phone, once the user has seen what changes in this one (UJ-06). */
@HiltViewModel
class JoinGroupViewModel
    @Inject
    constructor(
        private val sharing: GroupSharing,
        private val import: GroupImport,
        private val files: TextFiles,
    ) : ViewModel() {
        private val screen = MutableStateFlow<JoinGroupUiState>(Start())

        /** What the user has given, while it asks for a password. */
        private var locked: String? = null

        /** The camera sees the same code many times each second. */
        private var lastSeen: Secret? = null

        val state: StateFlow<JoinGroupUiState> = screen.asStateFlow()

        fun onEvent(event: JoinGroupUiEvent) {
            when (event) {
                is JoinGroupUiEvent.ScanClicked -> {
                    lastSeen = null
                    screen.value =
                        if (event.isCameraAllowed) Start(isScanning = true) else failed(AppError.CameraNotAllowed)
                }

                is JoinGroupUiEvent.CameraFailed -> {
                    screen.value = failed(AppError.CameraUnavailable)
                }

                is JoinGroupUiEvent.CodeSeen -> {
                    look(event.text)
                }

                is JoinGroupUiEvent.FileChosen -> {
                    screen.value = Start(isReading = true)
                    viewModelScope.launch {
                        when (val text = files.read(event.address)) {
                            is AppResult.Ok -> open(text.value)
                            is AppResult.Err -> screen.value = failed(text.error)
                        }
                    }
                }

                is JoinGroupUiEvent.PasswordChanged -> {
                    screen.value = Locked(Unlocking(event.password))
                }

                is JoinGroupUiEvent.PasswordConfirmed -> {
                    unlock()
                }

                is JoinGroupUiEvent.JoinClicked -> {
                    join()
                }

                is JoinGroupUiEvent.Cancelled -> {
                    screen.value = Start()
                }
            }
        }

        private fun look(text: Secret) {
            val now = screen.value as? Start ?: return
            if (!now.isScanning || now.isReading || text == lastSeen) return
            lastSeen = text
            screen.value = now.copy(isReading = true)
            viewModelScope.launch { open(text.revealText()) }
        }

        private suspend fun open(text: String) {
            when (val result = sharing.read(text).flatMap { import.review(it) }) {
                is AppResult.Ok -> {
                    screen.value = Review(result.value)
                }

                is AppResult.Err -> {
                    if (result.error == AppError.PasswordNeeded) {
                        locked = text
                        screen.value = Locked()
                    } else {
                        // The camera goes on: maybe there was another code around.
                        screen.update { failed(result.error, isScanning = (it as? Start)?.isScanning == true) }
                    }
                }
            }
        }

        private fun unlock() {
            val asked = (screen.value as? Locked)?.unlocking
            val text = locked
            if (asked == null || text == null || asked.isOpening) return
            screen.value = Locked(Unlocking(asked.password, isOpening = true))
            viewModelScope.launch {
                val result = sharing.read(text, asked.password.revealText()).flatMap { import.review(it) }
                // The user can leave while it opens.
                screen.update { if (it is Locked && it.unlocking.password == asked.password) it.after(result) else it }
            }
        }

        private fun Locked.after(result: AppResult<GroupReview>): JoinGroupUiState =
            when (result) {
                is AppResult.Ok -> Review(result.value)
                is AppResult.Err -> Locked(unlocking.copy(isOpening = false, error = result.error))
            }

        private fun join() {
            val asked = screen.value as? Review ?: return
            if (asked.isSaving) return
            screen.value = asked.copy(isSaving = true, error = null)
            viewModelScope.launch {
                val review = asked.review
                screen.value =
                    when (val result = import.apply(review)) {
                        is AppResult.Ok -> Joined(review.content.channel.name, review.needsNode)
                        is AppResult.Err -> asked.copy(isSaving = false, error = result.error)
                    }
            }
        }

        private fun failed(
            error: AppError,
            isScanning: Boolean = false,
        ) = Start(isScanning, error = error)
    }

private val GroupReview.needsNode: Boolean get() = !hasChannel || isNetworkChanged
