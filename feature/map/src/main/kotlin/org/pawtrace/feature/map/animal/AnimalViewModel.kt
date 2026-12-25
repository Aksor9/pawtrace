package org.pawtrace.feature.map.animal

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
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.search.SearchAssistant
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.minutes

/** Where one animal is, and what can be asked to its collar (SDD §14.2). */
@HiltViewModel(assistedFactory = AnimalViewModel.Factory::class)
class AnimalViewModel
    @AssistedInject
    constructor(
        @Assisted id: String,
        search: AnimalSearch,
        private val collars: CollarControl,
        private val assistant: SearchAssistant,
        settings: SettingsRepository,
        headings: HeadingSource,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(id: String): AnimalViewModel
        }

        private val problem = MutableStateFlow<AnimalProblem?>(null)
        private val closing = Channel<AnimalUiEffect>(Channel.CONFLATED)
        val effects: Flow<AnimalUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<AnimalUiState> =
            combine(
                search
                    .sight(SubjectId(id), LocationUse.MAP)
                    .onEach { if (it == null) closing.send(AnimalUiEffect.Close) },
                settings.settings,
                assistant.question,
                problem,
            ) { sight, settings, question, problem ->
                if (sight == null) {
                    AnimalUiState.Loading
                } else {
                    AnimalUiState.Content(
                        sight,
                        settings[Defaults.UI_UNITS],
                        settings[Defaults.UI_COORDINATE_FORMAT],
                        trackDuration = settings[Defaults.POS_TRACK_DURATION_MIN].minutes,
                        question,
                        problem,
                    )
                }
            }.flowOn(dispatchers.default)
                .stateIn(viewModelScope, WHILE_VISIBLE, AnimalUiState.Loading)

        /** Apart from the state, because it changes many times per second. */
        val heading: StateFlow<Heading?> = headings.headings.stateIn(viewModelScope, WHILE_VISIBLE, null)

        fun onEvent(event: AnimalUiEvent) {
            viewModelScope.launch {
                val result =
                    when (event) {
                        is AnimalUiEvent.PositionRequested -> askCollar(collars::requestPosition)
                        is AnimalUiEvent.RingRequested -> askCollar(collars::ring)
                        is AnimalUiEvent.SearchRequested -> assistant.handle(event.request)
                    }
                problem.value = (result as? AppResult.Err)?.let { AnimalProblem(it.error, event) }
            }
        }

        /** To the collar that is on screen, although the animal has just changed it. */
        private suspend fun askCollar(order: suspend (NodeNum) -> AppResult<*>): AppResult<*>? {
            val content = state.value as? AnimalUiState.Content
            return content
                ?.sight
                ?.controls
                ?.collar
                ?.let { order(it) }
        }

        private companion object {
            /** So that a rotation does not start again. */
            val WHILE_VISIBLE = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)
        }
    }
