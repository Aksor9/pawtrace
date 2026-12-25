package org.pawtrace.feature.outings.walk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.designsystem.format.METERS_PER_KILOMETER
import org.pawtrace.core.designsystem.format.METERS_PER_MILE
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.Subject
import org.pawtrace.feature.outings.route.OutingMap
import org.pawtrace.feature.outings.route.OutingMaps

/** How the altitude and the speed of somebody changed along an outing (RF-EST-06, RF-EST-07). */
@HiltViewModel(assistedFactory = WalkViewModel.Factory::class)
class WalkViewModel
    @AssistedInject
    constructor(
        @Assisted("outing") outing: String,
        /** `null` for the user. */
        @Assisted("subject") subject: String?,
        maps: OutingMaps,
        subjects: SubjectRepository,
        settings: SettingsRepository,
        dispatchers: DispatcherProvider,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("outing") outing: String,
                @Assisted("subject") subject: String?,
            ): WalkViewModel
        }

        private val closing = Channel<WalkUiEffect>(Channel.CONFLATED)
        val effects: Flow<WalkUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<WalkUiState> =
            combine(maps.of(OutingId(outing)), subjects.subjects, settings.settings) { map, animals, settings ->
                val animal = animals.find { it.id.value == subject }
                val route = if (subject == null) map.routes?.user else map.routes?.animals?.get(animal?.id)
                route?.let { contentOf(animal, it, map, settings[Defaults.UI_UNITS]) } ?: WalkUiState.Loading
            }.onEach { if (it is WalkUiState.Loading) closing.send(WalkUiEffect.Close) }
                // Thousands of positions.
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), WalkUiState.Loading)

        private fun contentOf(
            animal: Subject?,
            route: ActivityRoute,
            map: OutingMap,
            units: Units,
        ) = WalkUiState.Content(
            subject = animal,
            route = route,
            charts = WalkCharts.of(route, units),
            splits = route.splits(if (units == Units.METRIC) METERS_PER_KILOMETER else METERS_PER_MILE),
            userRoute = map.routes?.user.takeIf { animal != null },
            units = units,
            regions = map.regions,
        )
    }

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
