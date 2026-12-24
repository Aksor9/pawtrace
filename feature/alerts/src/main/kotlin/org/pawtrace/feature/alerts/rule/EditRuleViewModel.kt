package org.pawtrace.feature.alerts.rule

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.alert.RuleDraft
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.RuleId
import kotlin.uuid.Uuid

/** Edits one rule (RF-ALR-01). What the user writes survives the death of the process. */
@HiltViewModel(assistedFactory = EditRuleViewModel.Factory::class)
class EditRuleViewModel
    @AssistedInject
    constructor(
        /** `null` for a new one. */
        @Assisted private val id: String?,
        private val saved: SavedStateHandle,
        private val alerts: AlertRepository,
        private val settings: SettingsRepository,
        subjects: SubjectRepository,
        places: PlaceRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(id: String?): EditRuleViewModel
        }

        private val work = MutableStateFlow<Work?>(null)
        private val closing = Channel<EditRuleUiEffect>(Channel.CONFLATED)
        private var failed: (suspend () -> AppResult<Unit>)? = null
        val effects: Flow<EditRuleUiEffect> = closing.receiveAsFlow()

        private val known = combine(places.geofences, places.markers, ::Pair)

        val state: StateFlow<EditRuleUiState> =
            combine(
                work,
                subjects.subjects,
                subjects.groups,
                known,
                settings.settings,
            ) { work, all, groups, (zones, markers), settings ->
                if (work == null) return@combine EditRuleUiState.Loading
                EditRuleUiState.Form(
                    draft = work.draft,
                    id = work.old?.common?.id,
                    isChanged = work.draft != work.start,
                    settings = settings,
                    subjects = all.filter { !it.archived || it.id.value in work.draft.subjects },
                    groups = groups,
                    zones = zones,
                    markers = markers,
                    problems = if (work.hasTriedToSave) work.draft.problems else emptySet(),
                    error = work.error,
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, EditRuleUiState.Loading)

        init {
            viewModelScope.launch {
                val old = alerts.rules.first().find { it.common.id.value == id }
                val start = if (id == null) RuleDraft(RuleType.LEASH) else old?.let(RuleDraft::of)
                if (start == null) {
                    // The app was closed on this screen, and that rule is not there any more.
                    closing.send(EditRuleUiEffect.Close)
                } else {
                    work.value = Work(old, start, saved.draft ?: start)
                }
            }
        }

        fun onEvent(event: EditRuleUiEvent) {
            when (event) {
                is EditRuleUiEvent.Change -> change(event)
                is EditRuleUiEvent.SaveClicked -> save()
                is EditRuleUiEvent.DeleteConfirmed -> delete()
                is EditRuleUiEvent.Retried -> failed?.let(::finish)
            }
        }

        private fun change(event: EditRuleUiEvent.Change) {
            work.update { it?.copy(draft = it.draft.after(event), error = null) }
            saved.draft = work.value?.draft
        }

        private fun save() {
            work.update { it?.copy(hasTriedToSave = true) }
            val current = work.value ?: return
            if (current.draft.problems.isNotEmpty()) return
            val id = current.old?.common?.id ?: RuleId(Uuid.random().toString())
            finish {
                val rule = current.draft.toRule(id, settings.settings.first(), current.old)
                if (rule == null) AppResult.Err(AppError.InvalidInput("rule")) else alerts.saveRule(rule)
            }
        }

        private fun delete() {
            val old = work.value?.old ?: return
            finish { alerts.deleteRule(old.common.id) }
        }

        /** One thing at a time, so that touching twice does not save two rules. */
        private fun finish(action: suspend () -> AppResult<Unit>) {
            if (work.value?.isBusy != false) return
            work.update { it?.copy(isBusy = true, error = null) }
            viewModelScope.launch {
                val result = action()
                failed = action.takeIf { result is AppResult.Err }
                work.update { it?.copy(isBusy = false, error = (result as? AppResult.Err)?.error) }
                if (result is AppResult.Ok) closing.send(EditRuleUiEffect.Close)
            }
        }

        private data class Work(
            val old: AlertRule?,
            val start: RuleDraft,
            val draft: RuleDraft,
            val hasTriedToSave: Boolean = false,
            val isBusy: Boolean = false,
            val error: AppError? = null,
        )
    }

private const val DRAFT = "draft"

private var SavedStateHandle.draft: RuleDraft?
    get() = get<String>(DRAFT)?.let { Json.decodeFromString<RuleDraft>(it) }
    set(value) = set(DRAFT, value?.let { Json.encodeToString(it) })
