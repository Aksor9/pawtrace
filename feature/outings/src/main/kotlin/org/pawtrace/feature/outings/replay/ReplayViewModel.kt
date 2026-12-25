package org.pawtrace.feature.outings.replay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.outings.route.OutingMaps
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** Shows an outing again (RF-SAL-04). */
@HiltViewModel(assistedFactory = ReplayViewModel.Factory::class)
class ReplayViewModel
    @AssistedInject
    constructor(
        @Assisted outing: String,
        maps: OutingMaps,
        subjects: SubjectRepository,
        private val settings: SettingsRepository,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(outing: String): ReplayViewModel
        }

        private val choice = MutableStateFlow(Choice())
        private val closing = Channel<ReplayUiEffect>(Channel.CONFLATED)
        val effects: Flow<ReplayUiEffect> = closing.receiveAsFlow()

        /** It only changes with what the user wants to see, and not at each moment. */
        private val scenes =
            combine(
                maps.of(OutingId(outing)),
                subjects.subjects,
                choice.map { it.hidden to it.part }.distinctUntilChanged(),
            ) { map, animals, (hidden, part) -> ReplayScene.of(map, animals, hidden, part) }
                .onEach { if (it == null) closing.send(ReplayUiEffect.Close) }
                .filterNotNull()
                // Thousands of positions.
                .flowOn(dispatchers.default)

        val state: StateFlow<ReplayUiState> =
            combine(scenes, choice, settings.settings) { scene, choice, settings ->
                scene.at(choice.moment ?: scene.part.start).copy(
                    isPlaying = choice.isPlaying,
                    speed = settings.replaySpeed(),
                    units = settings[Defaults.UI_UNITS],
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), ReplayUiState.Loading)

        private val content get() = state.value as? ReplayUiState.Content

        init {
            viewModelScope.launch {
                choice.map { it.isPlaying }.distinctUntilChanged().collectLatest { isPlaying ->
                    while (isPlaying) {
                        delay(TICK)
                        advance()
                    }
                }
            }
        }

        fun onEvent(event: ReplayUiEvent) {
            when (event) {
                is ReplayUiEvent.PlayClicked -> play()
                is ReplayUiEvent.Left -> choice.update { it.copy(isPlaying = false) }
                is ReplayUiEvent.MomentChosen -> choice.update { it.copy(moment = event.moment) }
                is ReplayUiEvent.SlowerClicked -> changeSpeed { it / 2 }
                is ReplayUiEvent.FasterClicked -> changeSpeed { it * 2 }
                is ReplayUiEvent.AnimalToggled -> toggle(event.id)
                is ReplayUiEvent.FromHereClicked -> cut { it.moment..it.part.endInclusive }
                is ReplayUiEvent.UntilHereClicked -> cut { it.part.start..it.moment }
                is ReplayUiEvent.WholeClicked -> choice.update { it.copy(part = null) }
            }
        }

        /** From the start if it had ended. */
        private fun play() {
            val now = content ?: return
            val isOver = now.moment >= now.part.endInclusive
            choice.update {
                it.copy(isPlaying = !it.isPlaying, moment = if (isOver) now.part.start else now.moment)
            }
        }

        private fun advance() {
            val now = content ?: return
            val next = now.moment + TICK * now.speed.times
            val end = now.part.endInclusive
            choice.update { it.copy(moment = minOf(next, end), isPlaying = it.isPlaying && next < end) }
        }

        private fun toggle(id: SubjectId) =
            choice.update { it.copy(hidden = if (id in it.hidden) it.hidden - id else it.hidden + id) }

        private fun cut(partOf: (ReplayUiState.Content) -> ClosedRange<Instant>) {
            val part = content?.let(partOf) ?: return
            if (part.start < part.endInclusive) choice.update { it.copy(part = part) }
        }

        /** The next time it is the same. */
        private fun changeSpeed(change: (Int) -> Int) {
            val times = content?.speed?.times ?: return
            val setting = Defaults.UI_REPLAY_SPEED
            viewModelScope.launch { settings.set(setting, change(times).coerceIn(setting.range)) }
        }

        private fun AppSettings.replaySpeed(): ReplaySpeed {
            val times = this[Defaults.UI_REPLAY_SPEED]
            val range = Defaults.UI_REPLAY_SPEED.range
            return ReplaySpeed(times, canBeSlower = times > range.first, canBeFaster = times < range.last)
        }

        private data class Choice(
            /** `null` for the start. */
            val moment: Instant? = null,
            val isPlaying: Boolean = false,
            val hidden: Set<SubjectId> = emptySet(),
            /** `null` for all of it. */
            val part: ClosedRange<Instant>? = null,
        )
    }

/** Often enough to look like a movement, and not so often that the map cannot follow it. */
private val TICK = 200.milliseconds

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
