package org.pawtrace.feature.outings.card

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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.file.BinaryFiles
import org.pawtrace.core.domain.outing.OutingJournal
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.route.OutingMaps

/** An image that sums up an outing, to send it to anybody (RF-EST-11). */
@HiltViewModel(assistedFactory = CardViewModel.Factory::class)
class CardViewModel
    @AssistedInject
    constructor(
        @Assisted outing: String,
        journal: OutingJournal,
        maps: OutingMaps,
        private val files: BinaryFiles,
        settings: SettingsRepository,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(outing: String): CardViewModel
        }

        private val id = OutingId(outing)
        private val work = MutableStateFlow(Work())
        private val orders = Channel<CardUiEffect>(Channel.CONFLATED)
        val effects: Flow<CardUiEffect> = orders.receiveAsFlow()

        /** What goes to the file while the user chooses where. */
        private var image: ByteArray? = null

        val state: StateFlow<CardUiState> =
            combine(
                journal.summary(id).onEach { if (it == null) orders.send(CardUiEffect.Close) },
                maps.of(id),
                settings.settings,
                work,
            ) { summary, map, settings, work ->
                summary?.let {
                    CardUiState.Content(it, map, settings[Defaults.UI_UNITS], work.showsPlace, work.progress)
                } ?: CardUiState.Loading
            }
                // Thousands of positions of each animal.
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), CardUiState.Loading)

        fun onEvent(event: CardUiEvent) {
            when (event) {
                // What has been saved was something else.
                is CardUiEvent.PlaceChanged -> work.value = Work(event.isShown)

                is CardUiEvent.PictureTaken -> ask(event.image)

                is CardUiEvent.FileChosen -> save(event.address)
            }
        }

        private fun ask(taken: ByteArray) {
            val outing = (state.value as? CardUiState.Content)?.summary?.outing ?: return
            image = taken
            show(CardProgress.None)
            orders.trySend(CardUiEffect.AskForFile(outing.name, outing.startedAt))
        }

        private fun save(address: String) {
            val taken = image
            if (taken == null) {
                show(CardProgress.Interrupted)
                return
            }
            image = null
            show(CardProgress.Saving)
            viewModelScope.launch {
                show(
                    when (val result = files.write(address, taken)) {
                        is AppResult.Ok -> CardProgress.Saved(address)
                        is AppResult.Err -> CardProgress.Failed(result.error)
                    },
                )
            }
        }

        private fun show(progress: CardProgress) = work.update { it.copy(progress = progress) }

        private data class Work(
            val showsPlace: Boolean = false,
            val progress: CardProgress = CardProgress.None,
        )
    }

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
