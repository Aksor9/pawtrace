package org.pawtrace.feature.outings.edit

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.OutingId

/**
 * The name of an outing, its notes and what counts for its numbers (RF-EST-10). What the user writes survives the
 * death of the process.
 */
@HiltViewModel(assistedFactory = EditOutingViewModel.Factory::class)
class EditOutingViewModel
    @AssistedInject
    constructor(
        @Assisted id: String,
        private val saved: SavedStateHandle,
        private val outings: OutingRepository,
        subjects: SubjectRepository,
        clock: Clock,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(id: String): EditOutingViewModel
        }

        private val openedAt = clock.now()
        private val draft = MutableStateFlow(saved.draft)
        private val error = MutableStateFlow<AppError?>(null)
        private var isSaving = false
        private val closing = Channel<EditOutingUiEffect>(Channel.CONFLATED)
        val effects: Flow<EditOutingUiEffect> = closing.receiveAsFlow()

        private val outing =
            outings.outings
                .map { all -> all.find { it.id == OutingId(id) } }
                .distinctUntilChanged()
                .onEach { if (it == null) closing.send(EditOutingUiEffect.Close) }

        val state: StateFlow<EditOutingUiState> =
            combine(outing, subjects.subjects, draft, error) { outing, animals, draft, error ->
                if (outing == null) {
                    EditOutingUiState.Loading
                } else {
                    val goers = animals.filter { it.id in outing.subjects }.sortedBy { it.name }
                    val end = outing.endedAt ?: maxOf(openedAt, outing.startedAt)
                    EditOutingUiState.Content(outing, goers, draft, end, error)
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), EditOutingUiState.Loading)

        fun onEvent(event: EditOutingUiEvent) {
            when (event) {
                is EditOutingUiEvent.Changed -> change(event.change)
                is EditOutingUiEvent.AnimalChecked -> check(event)
                is EditOutingUiEvent.SaveClicked -> save(event.usualName)
            }
        }

        private fun change(change: (OutingDraft) -> OutingDraft) {
            draft.update(change)
            saved.draft = draft.value
        }

        private fun check(event: EditOutingUiEvent.AnimalChecked) {
            val content = state.value as? EditOutingUiState.Content ?: return
            val leftOut = if (event.counts) content.leftOut - event.id else content.leftOut + event.id
            change { draft -> draft.copy(leftOut = leftOut.map { it.value }.toSet()) }
        }

        private fun save(usualName: String) {
            val content = state.value as? EditOutingUiState.Content
            val cut = content?.cut
            if (cut == null || isSaving) return
            isSaving = true
            viewModelScope.launch {
                val name = content.name.trim().ifEmpty { usualName }
                val result = outings.edit(content.outing.copy(name = name, notes = content.notes.trim(), cut = cut))
                error.value = (result as? AppResult.Err)?.error
                if (result is AppResult.Ok) closing.send(EditOutingUiEffect.Close) else isSaving = false
            }
        }
    }

private const val DRAFT = "draft"

private var SavedStateHandle.draft: OutingDraft
    get() = get<String>(DRAFT)?.let { Json.decodeFromString<OutingDraft>(it) } ?: OutingDraft()
    set(value) = set(DRAFT, Json.encodeToString(value))

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
