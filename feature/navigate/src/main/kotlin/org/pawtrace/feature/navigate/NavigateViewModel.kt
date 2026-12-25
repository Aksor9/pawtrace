package org.pawtrace.feature.navigate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.device.Compass
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.device.compass
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.search.FoundAnimals
import org.pawtrace.core.domain.search.SearchAssistant
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId

/** Takes the user to one animal (UJ-05). */
@HiltViewModel(assistedFactory = NavigateViewModel.Factory::class)
class NavigateViewModel
    @AssistedInject
    constructor(
        @Assisted id: String,
        search: AnimalSearch,
        private val collars: CollarControl,
        private val assistant: SearchAssistant,
        private val found: FoundAnimals,
        settings: SettingsRepository,
        headings: HeadingSource,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(id: String): NavigateViewModel
        }

        private val subject = SubjectId(id)
        private val isFound = MutableStateFlow(false)
        private val problem = MutableStateFlow<NavigateProblem?>(null)
        private val closing = Channel<NavigateUiEffect>(Channel.CONFLATED)
        val effects: Flow<NavigateUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<NavigateUiState> =
            combine(
                search
                    .sight(subject, LocationUse.NAVIGATION)
                    .onEach { if (it == null) closing.send(NavigateUiEffect.Close) },
                settings.settings,
                isFound,
                assistant.question,
                problem,
            ) { sight, settings, isFound, question, problem ->
                if (sight == null) {
                    NavigateUiState.Loading
                } else {
                    NavigateUiState.Content(sight, settings[Defaults.UI_UNITS], isFound, question, problem)
                }
            }.flowOn(dispatchers.default)
                .stateIn(viewModelScope, WHILE_VISIBLE, NavigateUiState.Loading)

        /** Apart from the state, because it changes many times per second. */
        val compass: StateFlow<Compass> = headings.compass.stateIn(viewModelScope, WHILE_VISIBLE, Compass.Starting)

        fun onEvent(event: NavigateUiEvent) {
            viewModelScope.launch {
                val error =
                    when (event) {
                        is NavigateUiEvent.PositionRequested -> askCollar(collars::requestPosition)
                        is NavigateUiEvent.RingRequested -> askCollar(collars::ring)
                        is NavigateUiEvent.SearchRequested -> assistant.handle(event.request).error
                        is NavigateUiEvent.Found -> found.markFound(subject).error
                    }
                if (event == NavigateUiEvent.Found && error == null) isFound.value = true
                problem.value = error?.let { NavigateProblem(it, event) }
            }
        }

        /** To the collar that is on screen, although the animal has just changed it. */
        private suspend fun askCollar(order: suspend (NodeNum) -> AppResult<*>): AppError? {
            val content = state.value as? NavigateUiState.Content
            return content
                ?.sight
                ?.controls
                ?.collar
                ?.let { order(it) }
                ?.error
        }

        private val AppResult<*>.error: AppError? get() = (this as? AppResult.Err)?.error

        private companion object {
            /** So that a rotation does not start again. */
            val WHILE_VISIBLE = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)
        }
    }
