package org.pawtrace.feature.settings.about

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.legal.LegalTexts
import org.pawtrace.core.domain.legal.ThirdPartyWork
import javax.inject.Inject

sealed interface WorksUiState {
    data object Loading : WorksUiState

    data class Failed(
        val error: AppError,
    ) : WorksUiState

    @Immutable
    data class Content(
        val works: List<ThirdPartyWork>,
    ) : WorksUiState
}

/** Everything that is inside the app and that others made (RNF-LEGAL-01). */
@HiltViewModel
class WorksViewModel
    @Inject
    constructor(
        private val texts: LegalTexts,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow<WorksUiState>(WorksUiState.Loading)
        val state: StateFlow<WorksUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() {
            viewModelScope.launch {
                mutableState.value =
                    when (val works = texts.works()) {
                        is AppResult.Ok -> WorksUiState.Content(works.value)
                        is AppResult.Err -> WorksUiState.Failed(works.error)
                    }
            }
        }
    }
