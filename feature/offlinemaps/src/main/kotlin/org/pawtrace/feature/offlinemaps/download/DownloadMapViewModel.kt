package org.pawtrace.feature.offlinemaps.download

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.map.MapDownloads
import org.pawtrace.core.domain.map.MapDraft
import org.pawtrace.core.domain.map.MapPlanner
import org.pawtrace.core.domain.map.forEveryone
import org.pawtrace.core.domain.map.isPending
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapSourceId
import javax.inject.Inject

/** Chooses a new map and says what it takes before it is downloaded (RF-OFF-02). */
@HiltViewModel
class DownloadMapViewModel
    @Inject
    constructor(
        private val inputs: DownloadMapInputs,
        private val offer: SourceOffer,
        private val planner: MapPlanner,
        private val downloads: MapDownloads,
        private val saved: SavedStateHandle,
    ) : ViewModel() {
        private val draft = MutableStateFlow(saved.readDraft())
        private val error = MutableStateFlow<AppError?>(null)
        private val attempts = MutableStateFlow(0)
        private val channel = Channel<DownloadMapUiEffect>(Channel.CONFLATED)
        val effects: Flow<DownloadMapUiEffect> = channel.receiveAsFlow()

        private val answers: Flow<Answer?> =
            combine(draft, inputs.sources, attempts) { draft, offered, attempt ->
                draft?.let { Question(it.area, it.chosenFrom(offered.map(OfferedSource::source)), attempt = attempt) }
            }.answeredBy(planner)

        private val details: Flow<DownloadDetails?> =
            combine(draft, inputs.sources, inputs.settings, answers) { draft, offered, settings, answer ->
                draft?.toDetails(offered, settings, answer)
            }

        private val offeredOverview: Flow<Overview?> =
            combine(inputs.maps, inputs.sources, inputs.settings, attempts) { maps, offered, settings, attempt ->
                val source = offered.map(OfferedSource::source).forEveryone
                val zoom = settings[Defaults.MAPS_OVERVIEW_ZOOM]
                val isMissing = source != null && maps.none { it.bounds.isWorld }
                if (isMissing) Question(BoundingBox.WORLD, listOf(source), zoom, attempt) else null
            }.answeredBy(planner).map { answer -> answer?.let { Overview.Offered(it.at(Int.MAX_VALUE)) } }

        /** The offer, or how the download goes after the user accepts it. */
        private val overview: Flow<Overview?> =
            combine(
                offeredOverview,
                saved.getStateFlow(DECLINED, false),
                inputs.maps,
                inputs.current,
            ) { offered, isDeclined, maps, current ->
                val coming = maps.find { it.bounds.isWorld && it.filePath == null && it.isPending }
                if (coming == null) {
                    offered.takeUnless { isDeclined }
                } else {
                    Overview.Downloading(current?.takeIf { it.region.id == coming.id }?.progress?.fraction)
                }
            }

        val state: StateFlow<DownloadMapUiState> =
            combine(
                combine(inputs.maps, inputs.user, inputs.settings, ::Triple),
                overview,
                details,
                error,
            ) { (maps, user, settings), overview, details, error ->
                val radiusKm = settings[Defaults.MAPS_DEFAULT_RADIUS_KM]
                DownloadMapUiState(maps, user, settings[Defaults.UI_UNITS], radiusKm, overview, details, error)
            }.stateIn(viewModelScope, WHILE_VISIBLE, DownloadMapUiState())

        fun onEvent(event: DownloadMapUiEvent) {
            when (event) {
                is DownloadMapUiEvent.OverviewClicked -> downloadOverview(event.name)
                is DownloadMapUiEvent.OverviewDeclined -> saved[DECLINED] = true
                is DownloadMapUiEvent.AreaChosen -> change { MapDraft(event.area, event.name) }
                is DownloadMapUiEvent.AreaReopened -> change { null }
                is DownloadMapUiEvent.NameChanged -> change { it?.copy(name = event.name) }
                is DownloadMapUiEvent.SourceToggled -> toggle(event.id)
                is DownloadMapUiEvent.KeyWritten -> save(event)
                is DownloadMapUiEvent.SourceRemoved -> attempt { offer.remove(event.id) }
                is DownloadMapUiEvent.ZoomChosen -> change { it?.withZoom(event.maxZoom) }
                is DownloadMapUiEvent.RetryClicked -> attempts.update { it + 1 }
                is DownloadMapUiEvent.DownloadClicked -> download()
            }
        }

        private fun change(change: (MapDraft?) -> MapDraft?) {
            draft.update(change)
            saved[DRAFT] = draft.value?.let { Json.encodeToString(it) }
            error.value = null
        }

        private fun toggle(id: MapSourceId) {
            viewModelScope.launch {
                val all = inputs.sources.first().map(OfferedSource::source)
                change { it?.toggle(id, all) }
            }
        }

        /** With its key the source can be used, and the user wrote it for that. */
        private fun save(event: DownloadMapUiEvent.KeyWritten) =
            attempt {
                offer.save(event.id, event.key).map {
                    val all = inputs.sources.first().map(OfferedSource::source)
                    change { draft ->
                        val isChosen = draft?.chosenFrom(all).orEmpty().any { it.id == event.id }
                        if (isChosen) draft else draft?.toggle(event.id, all)
                    }
                }
            }

        private fun downloadOverview(name: String) {
            val estimate = (state.value.overview as? Overview.Offered)?.estimate
            val plan = (estimate as? Estimate.Ready)?.plan ?: return
            attempt { downloads.add(plan, name) }
        }

        private fun download() {
            val details = state.value.details?.takeIf { it.canDownload } ?: return
            val plan = (details.estimate as Estimate.Ready).plan
            attempt {
                downloads.add(plan, details.name).map {
                    change { null }
                    channel.send(DownloadMapUiEffect.Close)
                }
            }
        }

        private fun attempt(action: suspend () -> AppResult<Unit>) {
            viewModelScope.launch { error.value = (action() as? AppResult.Err)?.error }
        }

        private fun MapDraft.toDetails(
            offered: List<OfferedSource>,
            settings: AppSettings,
            answer: Answer?,
        ): DownloadDetails {
            val all = offered.map(OfferedSource::source)
            val chosen = chosenFrom(all)
            val zoom = zoomFrom(all, settings)
            return DownloadDetails(
                area = area,
                name = name,
                sources = offered.map { SourceChoice(it.source, it.source in chosen, it.needsKey, it.isOwn) },
                maxZoom = zoom,
                zooms = zoomsFrom(all),
                estimate = answer?.takeIf { it.isAbout(area, chosen) }?.at(zoom) ?: Estimate.Measuring,
            )
        }

        private companion object {
            const val DRAFT = "draft"
            const val DECLINED = "isOverviewDeclined"

            /** A turn of the phone does not start everything again. */
            val WHILE_VISIBLE = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)

            fun SavedStateHandle.readDraft(): MapDraft? = get<String>(DRAFT)?.let { Json.decodeFromString(it) }
        }
    }
