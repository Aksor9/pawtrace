package org.pawtrace.feature.outings.start

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.outing.Checklist
import org.pawtrace.core.domain.outing.OutingChecks
import org.pawtrace.core.domain.outing.OutingKeeper
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.SubjectId
import javax.inject.Inject

/** What an outing needs, and its start (RF-SAL-01). What the user writes survives the death of the process. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NewOutingViewModel
    @Inject
    constructor(
        private val saved: SavedStateHandle,
        private val keeper: OutingKeeper,
        private val outingMode: OutingMode,
        checks: OutingChecks,
        settings: SettingsRepository,
        clock: Clock,
    ) : ViewModel() {
        private val today = clock.now()
        private val draft = MutableStateFlow(saved.draft)
        private val error = MutableStateFlow<AppError?>(null)
        private val question = MutableStateFlow<OutingModeQuestion?>(null)
        private val returns = MutableStateFlow(0)
        private var isBusy = false
        private var failed: (suspend () -> AppResult<*>)? = null
        private val starts = Channel<NewOutingUiEffect>(Channel.CONFLATED)
        val effects: Flow<NewOutingUiEffect> = starts.receiveAsFlow()

        val state: StateFlow<NewOutingUiState> =
            combine(
                returns.flatMapLatest { checks.checklist },
                draft,
                settings.settings,
                error,
                question,
            ) { checklist, draft, settings, error, question ->
                NewOutingUiState(
                    checklist = checklist,
                    goers = draft.goersOf(checklist),
                    name = draft.name,
                    today = today,
                    previous = draft.previous ?: settings[Defaults.OUTING_INCLUDE_PREVIOUS_MIN].toString(),
                    error = error,
                    question = question,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), NewOutingUiState())

        fun onEvent(event: NewOutingUiEvent) {
            when (event) {
                is NewOutingUiEvent.AnimalChecked -> change { it.with(event) }
                is NewOutingUiEvent.OutingModeSwitched -> switch(event)
                is NewOutingUiEvent.OutingModeAnswered -> answer(event.isYes)
                is NewOutingUiEvent.NameChanged -> change { it.copy(name = event.name) }
                is NewOutingUiEvent.PreviousChanged -> change { it.copy(previous = event.text) }
                is NewOutingUiEvent.Returned -> returns.update { it + 1 }
                is NewOutingUiEvent.StartClicked -> start(event.usualName)
                is NewOutingUiEvent.Retried -> failed?.let(::attempt)
            }
        }

        private fun change(change: (Draft) -> Draft) {
            draft.update(change)
            saved.draft = draft.value
        }

        private fun Draft.with(event: NewOutingUiEvent.AnimalChecked): Draft {
            val goers = state.value.goers.mapTo(mutableSetOf()) { it.value }
            if (event.goes) goers += event.id.value else goers -= event.id.value
            return copy(goers = goers)
        }

        private fun switch(event: NewOutingUiEvent.OutingModeSwitched) =
            attempt {
                if (event.isOn) {
                    outingMode.costOf(event.id).also {
                        if (it is AppResult.Ok) question.value = OutingModeQuestion(event.id, it.value)
                    }
                } else {
                    outingMode.set(event.id, isOn = false)
                }
            }

        private fun answer(isYes: Boolean) {
            val animal = question.value?.animal ?: return
            question.value = null
            if (isYes) attempt { outingMode.set(animal, isOn = true) }
        }

        private fun start(usualName: String) {
            val state = state.value
            if (!state.canStart) return
            attempt {
                keeper.start(state.name.ifBlank { usualName }, state.goers, state.previousMin).also {
                    if (it is AppResult.Ok) starts.send(NewOutingUiEffect.Started)
                }
            }
        }

        /** Once at a time, so that touching twice does not say that there is already an outing. */
        private fun attempt(action: suspend () -> AppResult<*>) {
            if (isBusy) return
            isBusy = true
            viewModelScope.launch {
                val result = action()
                failed = action.takeIf { result is AppResult.Err }
                error.value = (result as? AppResult.Err)?.error
                // Once the outing has started, this screen is closing.
                isBusy = result is AppResult.Ok && result.value is Outing
            }
        }
    }

/** What the user has changed. What is `null` follows what the app proposes. */
@Serializable
internal data class Draft(
    val name: String = "",
    val goers: Set<String>? = null,
    val previous: String? = null,
) {
    /** At first, the animals that wear a tracker. */
    fun goersOf(checklist: Checklist): Set<SubjectId> =
        checklist.animals
            .filter { animal -> goers?.contains(animal.status.subject.id.value) ?: (animal.status.tracker != null) }
            .map { it.status.subject.id }
            .toSet()
}

private const val DRAFT = "draft"

private var SavedStateHandle.draft: Draft
    get() = get<String>(DRAFT)?.let { Json.decodeFromString<Draft>(it) } ?: Draft()
    set(value) = set(DRAFT, Json.encodeToString(value))

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
