package org.pawtrace.feature.map.places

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
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.component.PlaceIcons
import org.pawtrace.core.domain.place.MarkerDraft
import org.pawtrace.core.domain.place.PlaceDraft
import org.pawtrace.core.domain.place.PlaceKeeper
import org.pawtrace.core.domain.place.UsedPlaces
import org.pawtrace.core.domain.place.ZoneDraft
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MarkerId
import kotlin.uuid.Uuid

/** Edits one zone or one marker. What the user draws survives the death of the process. */
@HiltViewModel(assistedFactory = EditPlaceViewModel.Factory::class)
class EditPlaceViewModel
    @AssistedInject
    constructor(
        @Assisted private val kind: PlaceKind,
        /** `null` for a new one. */
        @Assisted oldId: String?,
        private val saved: SavedStateHandle,
        private val inputs: EditPlaceInputs,
        private val keeper: PlaceKeeper,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                kind: PlaceKind,
                oldId: String?,
            ): EditPlaceViewModel
        }

        private val isNew = oldId == null

        /** The same after the death of the process, so that nothing is saved twice. */
        private val id = oldId ?: saved[NEW_ID] ?: Uuid.random().toString().also { saved[NEW_ID] = it }
        private val work = MutableStateFlow<Work?>(null)
        private val closing = Channel<EditPlaceUiEffect>(Channel.CONFLATED)
        private var failed: (suspend () -> AppResult<Unit>)? = null
        val effects: Flow<EditPlaceUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<EditPlaceUiState> =
            combine(work, inputs.around(id), keeper.used) { work, around, used -> work.toUiState(around, used) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), EditPlaceUiState.Loading)

        init {
            viewModelScope.launch {
                val start = if (isNew) blank() else stored()
                if (start == null) {
                    // The app was closed on this screen, and that place is not there any more.
                    closing.send(EditPlaceUiEffect.Close)
                } else {
                    work.value = start.copy(draft = saved.readOver(start.draft))
                }
            }
        }

        private fun Work?.toUiState(
            around: Around,
            used: UsedPlaces,
        ): EditPlaceUiState {
            if (this == null) return EditPlaceUiState.Loading
            val zone = draft as? ZoneDraft
            return EditPlaceUiState.Form(
                draft = draft,
                isNew = isNew,
                isChanged = draft != initial,
                isUsed = if (kind == PlaceKind.ZONE) GeofenceId(id) in used.geofences else MarkerId(id) in used.markers,
                start = if (isNew) listOfNotNull(around.user).ifEmpty { places } else places,
                // Its centre means nothing.
                polygon = zone?.toGeofence(GeofenceId(id), NOWHERE, id, old)?.shape as? Geofence.Shape.Polygon,
                problem = if (hasTriedToSave) zone?.problem else null,
                error = error,
                around = around,
            )
        }

        private suspend fun blank(): Work {
            val radiusM = inputs.settings.settings.first()[Defaults.ALERT_ZONE_RADIUS_M]
            val draft =
                when (kind) {
                    PlaceKind.ZONE -> ZoneDraft(radiusM = radiusM)
                    PlaceKind.MARKER -> MarkerDraft(iconKey = PlaceIcons.all.first().key)
                }
            return Work(draft, places = inputs.lastPlaces())
        }

        private suspend fun stored(): Work? =
            when (kind) {
                PlaceKind.ZONE -> {
                    val radiusM = inputs.settings.settings.first()[Defaults.ALERT_ZONE_RADIUS_M]
                    inputs.places.geofences.first().find { it.id.value == id }?.let { old ->
                        val places =
                            when (val shape = old.shape) {
                                is Geofence.Shape.Circle -> listOf(shape.center)
                                is Geofence.Shape.Polygon -> shape.outer
                            }
                        Work(ZoneDraft.of(old, radiusM), places, old = old)
                    }
                }

                PlaceKind.MARKER -> {
                    inputs.places.markers.first().find { it.id.value == id }?.let { old ->
                        Work(MarkerDraft.of(old), listOf(old.position))
                    }
                }
            }

        fun onEvent(event: EditPlaceUiEvent) {
            when (event) {
                is EditPlaceUiEvent.Change -> change(event)
                is EditPlaceUiEvent.SaveClicked -> save(event)
                is EditPlaceUiEvent.DeleteConfirmed -> finish(::delete)
                is EditPlaceUiEvent.Retried -> failed?.let(::finish)
            }
        }

        private fun change(event: EditPlaceUiEvent.Change) {
            work.update { it?.copy(draft = it.draft.after(event), error = null) }
            work.value?.let { saved.write(it.draft) }
        }

        private fun save(event: EditPlaceUiEvent.SaveClicked) {
            work.update { it?.copy(hasTriedToSave = true) }
            val current = work.value ?: return
            // If the map has not moved, the place is still where it was.
            val center = event.center ?: current.places.firstOrNull() ?: return
            when (val draft = current.draft) {
                is ZoneDraft -> {
                    val zone = draft.toGeofence(GeofenceId(id), center, event.proposal, current.old)
                    if (zone != null) finish { keeper.save(zone) }
                }

                is MarkerDraft -> {
                    finish { keeper.save(draft.toMarker(MarkerId(id), center, event.proposal)) }
                }
            }
        }

        private suspend fun delete(): AppResult<Unit> =
            when (kind) {
                PlaceKind.ZONE -> keeper.delete(GeofenceId(id))
                PlaceKind.MARKER -> keeper.delete(MarkerId(id))
            }

        /** One thing at a time. */
        private fun finish(action: suspend () -> AppResult<Unit>) {
            if (work.value?.isBusy != false) return
            work.update { it?.copy(isBusy = true, error = null) }
            viewModelScope.launch {
                val result = action()
                failed = action.takeIf { result is AppResult.Err }
                work.update { it?.copy(isBusy = false, error = (result as? AppResult.Err)?.error) }
                if (result is AppResult.Ok) closing.send(EditPlaceUiEffect.Close)
            }
        }

        private data class Work(
            val draft: PlaceDraft,
            /** Where it is, or where the animals are if it is a new one. */
            val places: List<LatLonE7>,
            val initial: PlaceDraft = draft,
            /** Only of a zone. */
            val old: Geofence? = null,
            val hasTriedToSave: Boolean = false,
            val isBusy: Boolean = false,
            val error: AppError? = null,
        )

        private companion object {
            const val NEW_ID = "newId"
            const val STOP_MS = 5_000L
            val NOWHERE = LatLonE7(0, 0)
        }
    }
