package org.pawtrace.feature.alerts.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.alert.DefaultAlertRules
import org.pawtrace.core.domain.alert.RuleAudience
import org.pawtrace.core.domain.alert.RuleDraft
import org.pawtrace.core.domain.alert.withEnabled
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.freshness.FreshnessTicker
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertRule
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** What is happening, what the app watches and how it tells the user (RF-ALR-01, RF-ALR-09). */
@HiltViewModel
class AlertsViewModel
    @Inject
    constructor(
        private val alerts: AlertRepository,
        subjects: SubjectRepository,
        places: PlaceRepository,
        private val settings: SettingsRepository,
        private val notifier: Notifier,
        private val clock: Clock,
    ) : ViewModel() {
        private class Failure(
            val change: AlertsUiEvent.Change,
            val error: AppError,
        )

        private val failure = MutableStateFlow<Failure?>(null)
        private val access = MutableStateFlow(notifier.access())

        private val names: Flow<Names> =
            combine(
                subjects.subjects,
                subjects.groups,
                places.geofences,
                places.markers,
            ) { all, groups, zones, markers ->
                Names(
                    all.associate { it.id.value to it.name },
                    groups.associate { it.id.value to it.name },
                    zones.associate { it.id.value to it.name },
                    markers.associate { it.id.value to it.name },
                )
            }

        private val content: Flow<AlertsUiState> =
            combine(alerts.active, alerts.rules, names, settings.settings) { active, rules, names, settings ->
                AlertsUiState(
                    isLoading = false,
                    active = active.map { ActiveAlert(it, names.subjects[it.subjectId?.value]) },
                    rules = rules.map { it.toItem(names, settings) }.sortedWith(ORDER),
                    settings = settings,
                )
            }

        val state: StateFlow<AlertsUiState> =
            combine(
                content,
                access,
                failure,
                FreshnessTicker(clock, settings.settings).ticks,
            ) { content, access, failure, now ->
                content.copy(now = now, access = access, error = failure?.error)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(LINGER_MS), AlertsUiState())

        fun onEvent(event: AlertsUiEvent) {
            when (event) {
                is AlertsUiEvent.Change -> store(event)
                is AlertsUiEvent.Returned -> access.value = notifier.access()
                is AlertsUiEvent.Retried -> failure.value?.change?.let(::store)
            }
        }

        private fun store(change: AlertsUiEvent.Change) {
            viewModelScope.launch {
                val result =
                    when (change) {
                        is AlertsUiEvent.Acknowledged -> {
                            alerts.acknowledge(change.id, clock.now())
                        }

                        is AlertsUiEvent.Snoozed -> {
                            val pause = settings.settings.first()[Defaults.ALERT_SNOOZE_SEC].seconds
                            alerts.snooze(change.id, clock.now() + pause)
                        }

                        is AlertsUiEvent.RuleSwitched -> {
                            alerts.saveRule(change.rule.withEnabled(change.isOn))
                        }

                        is AlertsUiEvent.LockScreenSwitched -> {
                            settings.set(Defaults.ALERT_CRITICAL_FULL_SCREEN, change.isOn)
                        }
                    }
                failure.value = (result as? AppResult.Err)?.let { Failure(change, it.error) }
            }
        }
    }

/** By identifier. */
private class Names(
    val subjects: Map<String, String>,
    val groups: Map<String, String>,
    val zones: Map<String, String>,
    val markers: Map<String, String>,
)

private fun AlertRule.toItem(
    names: Names,
    settings: AppSettings,
): RuleItem =
    RuleDraft.of(this).let { draft ->
        RuleItem(
            rule = this,
            type = draft.type,
            audience = draft.audience,
            names =
                when (draft.audience) {
                    RuleAudience.EVERYONE -> emptyList()
                    RuleAudience.GROUPS -> draft.groups.mapNotNull(names.groups::get)
                    RuleAudience.SUBJECTS -> draft.subjects.mapNotNull(names.subjects::get)
                }.sorted(),
            place = names.zones[draft.zone] ?: names.markers[draft.marker],
            limit =
                draft.type.numbers
                    .firstOrNull()
                    ?.let { draft.valueOf(it, settings) },
        )
    }

/** Those that the app comes with go first, always in the same order. */
private val ORDER =
    compareBy<RuleItem> { !DefaultAlertRules.contains(it.rule.common.id) }
        .thenBy { it.type }
        .thenBy { it.rule.common.id.value }

/** So that a rotation does not start again. */
private const val LINGER_MS = 5_000L
