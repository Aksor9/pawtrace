package org.pawtrace.feature.offlinemaps.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.megabytes
import org.pawtrace.core.domain.map.CurrentDownload
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapDownloads
import org.pawtrace.core.domain.map.MapImports
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.map.MapUpdates
import org.pawtrace.core.domain.map.RegionDownload
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import javax.inject.Inject
import kotlin.math.floor

/** The maps of the phone and the room that they take, as they change. */
class MapShelf
    @Inject
    constructor(
        private val regions: MapRegionStore,
        private val download: RegionDownload,
        private val downloader: MapDownloader,
        private val settings: SettingsRepository,
    ) {
        class Content(
            val maps: List<ShownMap>,
            val storage: MapStorage,
        )

        /** Each percentage once: nobody sees the rest, and the files are measured each time. */
        private val progress: Flow<Pair<RegionId, Float>?> =
            download.current.map { it?.rounded() }.distinctUntilChanged()

        /** First the maps that are not here yet, so that nobody has to look for the one that is coming. */
        val content: Flow<Content> =
            combine(regions.regions, progress, settings.settings) { regions, progress, settings ->
                val space = downloader.space()
                Content(
                    maps =
                        regions.sortedBy { it.filePath != null }.map { region ->
                            val isDownloading =
                                region.status == RegionStatus.DOWNLOADING && region.id == progress?.first
                            ShownMap(region, progress?.second?.takeIf { isDownloading })
                        },
                    storage =
                        MapStorage(
                            used = space.usedBytes,
                            quota = settings[Defaults.MAPS_MAX_STORAGE_MB].megabytes,
                            freeInPhone = space.freeBytes,
                        ),
                )
            }.conflate()

        private fun CurrentDownload.rounded(): Pair<RegionId, Float>? =
            progress?.let { region.id to floor(it.fraction * PERCENT) / PERCENT }

        private companion object {
            const val PERCENT = 100
        }
    }

/** Manages the maps of the phone (RF-OFF-05, RF-OFF-06). */
@HiltViewModel
class OfflineMapsViewModel
    @Inject
    constructor(
        shelf: MapShelf,
        private val downloads: MapDownloads,
        private val imports: MapImports,
        sources: MapSourceRegistry,
        updates: MapUpdates,
    ) : ViewModel() {
        private val error = MutableStateFlow<AppError?>(null)

        val state: StateFlow<OfflineMapsUiState> =
            combine(shelf.content, imports.state, error) { content, import, error ->
                OfflineMapsUiState(content.maps, content.storage, import, error)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), OfflineMapsUiState())

        init {
            viewModelScope.launch {
                // Without network the list is still useful, so only a wrong catalogue is worth a message.
                val refreshed = sources.refresh()
                if (refreshed == INVALID_CATALOGUE) error.value = AppError.MapCatalogueInvalid
                updates.find()
            }
        }

        fun onEvent(event: OfflineMapsUiEvent) {
            when (event) {
                is OfflineMapsUiEvent.FilePicked -> imports.start(event.address)
                is OfflineMapsUiEvent.ImportCleared -> imports.clear()
                is OfflineMapsUiEvent.ErrorCleared -> error.value = null
                is OfflineMapsUiEvent.OnMap -> change(event)
            }
        }

        private fun change(event: OfflineMapsUiEvent.OnMap) {
            viewModelScope.launch {
                val result =
                    when (event) {
                        is OfflineMapsUiEvent.ResumeClicked -> downloads.resume(event.id)
                        is OfflineMapsUiEvent.PauseClicked -> downloads.pause(event.id)
                        is OfflineMapsUiEvent.CancelClicked -> downloads.cancel(event.id)
                        is OfflineMapsUiEvent.DeleteConfirmed -> downloads.delete(event.id)
                        is OfflineMapsUiEvent.Renamed -> downloads.rename(event.id, event.name)
                        is OfflineMapsUiEvent.KindChanged -> downloads.changeKind(event.id, event.kind)
                    }
                error.value = (result as? AppResult.Err)?.error
            }
        }

        private companion object {
            /** A turn of the phone does not start everything again. */
            const val STOP_AFTER_MS = 5_000L
            val INVALID_CATALOGUE = AppResult.Err(AppError.MapCatalogueInvalid)
        }
    }
