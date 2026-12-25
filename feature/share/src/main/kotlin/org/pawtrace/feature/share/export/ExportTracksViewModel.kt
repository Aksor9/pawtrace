package org.pawtrace.feature.share.export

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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.export.TrackExport
import org.pawtrace.core.domain.export.TrackFormat
import org.pawtrace.core.domain.export.TrackSelection
import org.pawtrace.core.domain.export.Tracks
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Takes the positions of an outing or of an animal to a file for other programs (UJ-07). */
@HiltViewModel(assistedFactory = ExportTracksViewModel.Factory::class)
class ExportTracksViewModel
    @AssistedInject
    constructor(
        @Assisted outing: String?,
        @Assisted private val part: ClosedRange<Instant>?,
        private val export: TrackExport,
        subjects: SubjectRepository,
        outings: OutingRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            /**
             * @param outing `null` for everything that is stored about an animal.
             * @param part of the outing, or `null` for all of it.
             */
            fun create(
                outing: String?,
                part: ClosedRange<Instant>?,
            ): ExportTracksViewModel
        }

        private val outingId = outing?.let(::OutingId)
        private val work = MutableStateFlow(Work())

        /** What goes to the file while the user chooses where. */
        private var tracks: Tracks? = null

        private val questions = Channel<ExportTracksUiEffect>(Channel.CONFLATED)
        val effects: Flow<ExportTracksUiEffect> = questions.receiveAsFlow()

        val state: StateFlow<ExportTracksUiState> =
            combine(subjects.subjects, outings.outings, work, ::stateOf)
                .stateIn(viewModelScope, SharingStarted.Eagerly, ExportTracksUiState.Loading)

        fun onEvent(event: ExportTracksUiEvent) {
            when (event) {
                is ExportTracksUiEvent.AnimalChosen -> choose { copy(animal = event.animal) }
                is ExportTracksUiEvent.FormatChosen -> choose { copy(format = event.format) }
                is ExportTracksUiEvent.SaveClicked -> read()
                is ExportTracksUiEvent.FileChosen -> write(event.address)
            }
        }

        /** What has been saved was something else. */
        private fun choose(change: Work.() -> Work) =
            work.update { if (it.isWorking) it else it.change().copy(progress = ExportProgress.None) }

        private fun show(progress: ExportProgress) = work.update { it.copy(progress = progress) }

        /** First, so that nobody looks for a place for an empty file. */
        private fun read() {
            val asked = state.value as? ExportTracksUiState.Ready ?: return
            val selection = asked.selection
            if (selection == null || work.value.isWorking) return
            show(ExportProgress.Working)
            viewModelScope.launch {
                when (val result = export.read(selection)) {
                    is AppResult.Ok -> ask(result.value, asked.format)
                    is AppResult.Err -> show(ExportProgress.Failed(result.error))
                }
            }
        }

        private suspend fun ask(
            found: Tracks,
            format: TrackFormat,
        ) {
            if (found.isEmpty(format)) {
                show(ExportProgress.Nothing)
            } else {
                tracks = found
                show(ExportProgress.None)
                questions.send(ExportTracksUiEffect.AskForFile(found.name, found.at, format))
            }
        }

        private fun write(address: String) {
            val found = tracks
            if (found == null) {
                show(ExportProgress.Interrupted)
                return
            }
            tracks = null
            show(ExportProgress.Working)
            viewModelScope.launch {
                show(
                    when (val result = export.write(found, work.value.format, address)) {
                        is AppResult.Ok -> ExportProgress.Saved
                        is AppResult.Err -> ExportProgress.Failed(result.error)
                    },
                )
            }
        }

        private val ExportTracksUiState.Ready.selection: TrackSelection?
            get() = outingId?.let { TrackSelection.OfOuting(it, chosen, part) } ?: chosen?.let(TrackSelection::OfAnimal)

        private fun stateOf(
            subjects: List<Subject>,
            outings: List<Outing>,
            work: Work,
        ): ExportTracksUiState {
            val from = outings.find { it.id == outingId }
            val animals =
                when {
                    outingId == null -> subjects
                    from == null -> emptyList()
                    else -> subjects.filter { it.id in from.subjects }
                }.sortedWith(compareBy({ it.archived }, { it.name })).map { AnimalOption(it.id, it.name) }
            if (animals.isEmpty()) return ExportTracksUiState.Empty
            val ready = ExportTracksUiState.Ready(from?.name, animals, work.animal, work.format, work.progress, part)
            return if (work.animal == null && !ready.canChooseAll) ready.copy(chosen = animals.first().id) else ready
        }

        private data class Work(
            val animal: SubjectId? = null,
            val format: TrackFormat = TrackFormat.GPX,
            val progress: ExportProgress = ExportProgress.None,
        ) {
            val isWorking: Boolean get() = progress is ExportProgress.Working
        }
    }
