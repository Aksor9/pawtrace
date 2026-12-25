package org.pawtrace.feature.share.group

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.sharing.GroupPackage
import org.pawtrace.core.domain.sharing.GroupSharing
import org.pawtrace.core.domain.sharing.QrText
import org.pawtrace.feature.share.isShortPassword
import org.pawtrace.feature.share.qr.QrCode
import javax.inject.Inject

/** Gives the group to another phone, as a code or as a file (UJ-06). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShareGroupViewModel
    @Inject
    constructor(
        private val sharing: GroupSharing,
        private val files: TextFiles,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        private val drawing: CoroutineDispatcher = dispatchers.default
        private val work = MutableStateFlow(Work())
        private val attempts = MutableStateFlow(0)

        /** `false` when the answer is for another life of the app, which had another password. */
        private var hasAskedForFile = false

        val state: StateFlow<ShareGroupUiState> =
            combine(attempts.flatMapLatest { sharing.own }, work, ::stateOf)
                .stateIn(viewModelScope, SharingStarted.Eagerly, ShareGroupUiState.Loading)

        fun onEvent(event: ShareGroupUiEvent) {
            when (event) {
                is ShareGroupUiEvent.RetryClicked -> attempts.update { it + 1 }
                is ShareGroupUiEvent.PasswordChanged -> work.value = Work(event.password)
                is ShareGroupUiEvent.CodeAllowed -> share(::codeOf)
                is ShareGroupUiEvent.CodeHidden -> hideCode()
                is ShareGroupUiEvent.LockMissing -> show(SharingProgress.LockMissing)
                is ShareGroupUiEvent.FileAsked -> hasAskedForFile = true
                is ShareGroupUiEvent.FileChosen -> saveIn(event.address)
            }
        }

        private fun show(progress: SharingProgress) = work.update { it.copy(progress = progress) }

        private fun hideCode() =
            work.update { if (it.progress is SharingProgress.Code) it.copy(progress = SharingProgress.None) else it }

        private fun saveIn(address: String) =
            if (hasAskedForFile) share { save(it, address) } else show(SharingProgress.Interrupted)

        private fun share(give: suspend (text: String) -> SharingProgress) {
            val asked = work.value
            if (asked.password.isShortPassword || asked.progress is SharingProgress.Working) return
            show(SharingProgress.Working)
            viewModelScope.launch {
                val content = (sharing.own.first() as? AppResult.Ok)?.value
                val password = asked.password.revealText().ifEmpty { null }
                val progress = content?.let { give(sharing.write(it, password)) } ?: SharingProgress.None
                // If the user has written another password in the meantime, this one no longer helps.
                work.update { if (it.password == asked.password) it.copy(progress = progress) else it }
            }
        }

        private suspend fun codeOf(text: String): SharingProgress =
            withContext(drawing) { QrCode.of(QrText.of(text))?.let { SharingProgress.Code(it) } }
                ?: SharingProgress.TooBig

        private suspend fun save(
            text: String,
            address: String,
        ): SharingProgress =
            when (val result = files.write(address, text)) {
                is AppResult.Ok -> SharingProgress.Saved
                is AppResult.Err -> SharingProgress.Failed(result.error)
            }

        private fun stateOf(
            own: AppResult<GroupPackage?>,
            work: Work,
        ): ShareGroupUiState =
            when (own) {
                is AppResult.Err -> {
                    ShareGroupUiState.Failed(own.error)
                }

                is AppResult.Ok -> {
                    own.value?.let {
                        ShareGroupUiState.Ready(
                            it.channel.name,
                            it.animals.size,
                            work.password,
                            work.progress,
                        )
                    } ?: ShareGroupUiState.NoChannel
                }
            }

        private data class Work(
            val password: Secret = Secret(""),
            val progress: SharingProgress = SharingProgress.None,
        )
    }
