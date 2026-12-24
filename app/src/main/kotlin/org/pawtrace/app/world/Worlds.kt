package org.pawtrace.app.world

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.app.AppScope
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/** What the user sees when the app opens. */
sealed interface Stage {
    /** The settings are not read yet. */
    data object Loading : Stage

    /** The user has not decided which animals to see (UJ-01). */
    data object Welcome : Stage

    data class Inside(
        val world: World,
    ) : Stage
}

/** Keeps the world that the user chose, and only that one. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class Worlds
    @Inject
    constructor(
        settings: SettingsRepository,
        collars: Provider<CollarWorld>,
        simulator: SimulatedWorld,
        @AppScope scope: CoroutineScope,
    ) {
        @Volatile
        private var last: World? = null

        val stage: StateFlow<Stage> =
            settings.settings
                .map { it[Defaults.DEMO_ANIMAL_SOURCE] to it[Defaults.DEMO_SCENARIO] }
                .distinctUntilChanged()
                .flatMapLatest { (source, scenario) ->
                    when (source) {
                        AnimalSource.UNDECIDED -> flowOf(Stage.Welcome)
                        AnimalSource.COLLARS -> flow { emit(Stage.Inside(collars.get().world)) }
                        AnimalSource.SIMULATOR -> simulator.play(scenario).map(Stage::Inside)
                    }
                }.onEach { if (it is Stage.Inside) last = it.world }
                .stateIn(scope, SharingStarted.Eagerly, Stage.Loading)

        /**
         * The world of the screens that are being created. When the user leaves it, there can still be one
         * that is about to close, and it goes on with the world that it knows.
         */
        val current: World get() = checkNotNull(last) { "There are no screens before there is a world" }
    }
