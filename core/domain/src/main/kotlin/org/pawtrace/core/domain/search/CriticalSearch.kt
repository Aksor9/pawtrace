package org.pawtrace.core.domain.search

import kotlinx.coroutines.flow.combine
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AutoSearch
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Severity

/** With `cmd.searchMode.autoOnCritical`, a critical alert turns on the search without asking (RF-ACT-06). */
public class CriticalSearch(
    private val alerts: AlertRepository,
    private val settings: SettingsRepository,
    private val mode: SearchMode,
    private val clock: Clock,
    private val logger: Logger,
) {
    /**
     * Works while it is not cancelled. Each alert counts only once: when the user turns a search off or its time
     * ends, it stays off. Those from before are not new, because the app can have been closed for a while.
     */
    public suspend fun run() {
        val start = clock.now()
        val seen = mutableSetOf<AlertEventId>()
        combine(alerts.active, settings.settings) { active, current ->
            val isAutomatic = current[Defaults.CMD_SEARCH_MODE_AUTO_ON_CRITICAL] == AutoSearch.ALWAYS
            if (isAutomatic) active.filter { it.triggeredAt >= start && it.needsSearch } else emptyList()
        }.collect { urgent ->
            urgent.filter { seen.add(it.id) }.forEach { alert ->
                val result = mode.start(alert.subjectId)
                if (result is AppResult.Err) logger.log(LogLevel.WARN, "search", "Not started: ${result.error.code}")
            }
        }
    }
}

/** With little battery, more positions are the last thing that a collar needs. */
public val AlertEvent.needsSearch: Boolean
    get() = severity == Severity.CRITICAL && subjectId != null && details !is AlertDetails.BatteryLevel
