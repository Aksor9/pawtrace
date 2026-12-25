package org.pawtrace.feature.offlinemaps.source

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.map.MapSourceDraft
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.MapSourceId
import javax.inject.Inject
import kotlin.uuid.Uuid

@Immutable
data class AddSourceUiState(
    /** `null` while it loads. */
    val draft: MapSourceDraft? = null,
    /** What is missing, once the user has tried to save it. */
    val problems: Set<MapSourceDraft.Problem> = emptySet(),
    val error: AppError? = null,
)

sealed interface AddSourceUiEvent {
    data class Changed(
        val draft: MapSourceDraft,
    ) : AddSourceUiEvent

    data object SaveClicked : AddSourceUiEvent
}

/** Adds a source of maps that is not in the catalogue (RF-OFF-01). */
@HiltViewModel
class AddSourceViewModel
    @Inject
    constructor(
        private val sources: MapSourceRegistry,
        private val settings: SettingsRepository,
        private val saved: SavedStateHandle,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(AddSourceUiState())
        private val channel = Channel<Unit>(Channel.CONFLATED)
        val state: StateFlow<AddSourceUiState> = mutableState.asStateFlow()

        /** It is saved, and there is nothing else to do here. */
        val done: Flow<Unit> = channel.receiveAsFlow()

        init {
            viewModelScope.launch {
                val old = saved.get<String>(DRAFT)?.let { Json.decodeFromString<MapSourceDraft>(it) }
                val new = MapSourceDraft(maxZoom = settings.settings.first()[Defaults.MAPS_OWN_SOURCE_MAX_ZOOM])
                mutableState.value = AddSourceUiState(old ?: new)
            }
        }

        fun onEvent(event: AddSourceUiEvent) {
            when (event) {
                is AddSourceUiEvent.Changed -> {
                    saved[DRAFT] = Json.encodeToString(event.draft)
                    mutableState.update { now ->
                        // A problem goes away as soon as it is solved, and new ones wait until the next attempt.
                        AddSourceUiState(event.draft, now.problems intersect event.draft.problems)
                    }
                }

                is AddSourceUiEvent.SaveClicked -> {
                    viewModelScope.launch { save() }
                }
            }
        }

        private suspend fun save() {
            val draft = state.value.draft ?: return
            val tileBytes = settings.settings.first()[Defaults.MAPS_TYPICAL_TILE_BYTES]
            val source = draft.toSource(MapSourceId("own-${Uuid.random()}"), tileBytes)
            if (source == null) {
                mutableState.update { it.copy(problems = draft.problems) }
                return
            }
            when (val result = sources.add(source, draft.areTermsAccepted)) {
                is AppResult.Ok -> channel.send(Unit)
                is AppResult.Err -> mutableState.update { it.copy(error = result.error) }
            }
        }

        private companion object {
            const val DRAFT = "draft"
        }
    }
