package org.pawtrace.feature.alerts.log

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.AlertEvent
import javax.inject.Inject
import kotlin.time.Instant

@Immutable
data class AlertLogUiState(
    val isLoading: Boolean = true,
    /** Newest first. */
    val alerts: List<PastAlert> = emptyList(),
    val units: Units = Units.METRIC,
    val now: Instant = Instant.DISTANT_PAST,
)

/** It can also be going on. */
data class PastAlert(
    val event: AlertEvent,
    /** `null` for those about the gateway. */
    val subjectName: String? = null,
)

/** Everything that happened, and what the user answered (RF-ALR-09). */
@HiltViewModel
class AlertLogViewModel
    @Inject
    constructor(
        alerts: AlertRepository,
        subjects: SubjectRepository,
        settings: SettingsRepository,
        clock: Clock,
    ) : ViewModel() {
        val state: StateFlow<AlertLogUiState> =
            combine(alerts.events, subjects.subjects, settings.settings) { events, all, settings ->
                val names = all.associate { it.id to it.name }
                AlertLogUiState(
                    isLoading = false,
                    alerts = events.map { PastAlert(it, names[it.subjectId]) },
                    units = settings[Defaults.UI_UNITS],
                    now = clock.now(),
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, AlertLogUiState())
    }
