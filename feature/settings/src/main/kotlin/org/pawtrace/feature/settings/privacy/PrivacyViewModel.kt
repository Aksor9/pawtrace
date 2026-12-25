package org.pawtrace.feature.settings.privacy

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.retention.FullDeletion
import javax.inject.Inject

@Immutable
data class PrivacyUiState(
    /** See [FullDeletion.fastCollars]. */
    val fastCollars: Int = 0,
    val deletion: DeletionProgress = DeletionProgress.None,
)

/** There is nothing after it goes well, because the app ends. */
sealed interface DeletionProgress {
    data object None : DeletionProgress

    data object Running : DeletionProgress

    data class Failed(
        val error: AppError,
    ) : DeletionProgress
}

/** What the app stores and how to delete it (SDD §15.3). */
@HiltViewModel
class PrivacyViewModel
    @Inject
    constructor(
        private val fullDeletion: FullDeletion,
    ) : ViewModel() {
        private val deletion = MutableStateFlow<DeletionProgress>(DeletionProgress.None)

        val state: StateFlow<PrivacyUiState> =
            combine(fullDeletion.fastCollars, deletion, ::PrivacyUiState)
                .stateIn(viewModelScope, SharingStarted.Eagerly, PrivacyUiState())

        /** The user has already confirmed it. */
        fun onDeleteEverything() {
            if (deletion.value == DeletionProgress.Running) return
            deletion.value = DeletionProgress.Running
            viewModelScope.launch {
                val result = fullDeletion.run()
                if (result is AppResult.Err) deletion.value = DeletionProgress.Failed(result.error)
            }
        }
    }
