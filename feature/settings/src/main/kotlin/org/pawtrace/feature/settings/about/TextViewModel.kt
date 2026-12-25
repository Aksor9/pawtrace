package org.pawtrace.feature.settings.about

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.legal.LegalTexts

sealed interface TextUiState {
    data object Loading : TextUiState

    data class Failed(
        val error: AppError,
    ) : TextUiState

    @Immutable
    data class Content(
        val paragraphs: List<String>,
    ) : TextUiState
}

/** One of the texts of the licenses. */
@HiltViewModel(assistedFactory = TextViewModel.Factory::class)
class TextViewModel
    @AssistedInject
    constructor(
        @Assisted private val text: String,
        private val texts: LegalTexts,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(text: String): TextViewModel
        }

        private val mutableState = MutableStateFlow<TextUiState>(TextUiState.Loading)
        val state: StateFlow<TextUiState> = mutableState.asStateFlow()

        init {
            load()
        }

        fun load() {
            viewModelScope.launch {
                mutableState.value =
                    when (val read = texts.read(text)) {
                        is AppResult.Ok -> TextUiState.Content(paragraphsOf(read.value))
                        is AppResult.Err -> TextUiState.Failed(read.error)
                    }
            }
        }
    }
