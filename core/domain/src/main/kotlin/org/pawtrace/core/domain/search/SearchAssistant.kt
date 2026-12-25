package org.pawtrace.core.domain.search

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** What the user has to know before their first search (SDD §14.6). */
public data class SearchQuestion(
    /** `null` for all the animals. */
    public val target: SubjectId?,
    public val cost: FasterCost,
    /** Then the collars go back to their own pace. */
    public val duration: Duration,
)

/** What the user can say about the search mode. */
public sealed interface SearchRequest {
    /** @property target `null` for all the animals. */
    public data class Start(
        public val target: SubjectId? = null,
    ) : SearchRequest

    /** Yes to the [SearchQuestion]. */
    public data object Accept : SearchRequest

    public data object Decline : SearchRequest

    /** @property target `null` for all the animals. */
    public data class Stop(
        public val target: SubjectId? = null,
    ) : SearchRequest
}

/** Turns the search mode on and off for one screen. The first time, it explains the cost before. */
public class SearchAssistant(
    private val mode: SearchMode,
    private val costs: FasterCosts,
    private val settings: SettingsRepository,
) {
    private val asked = MutableStateFlow<SearchQuestion?>(null)

    /** What waits for an answer. */
    public val question: StateFlow<SearchQuestion?> = asked.asStateFlow()

    public suspend fun handle(request: SearchRequest): AppResult<Unit> =
        when (request) {
            is SearchRequest.Start -> start(request.target)
            is SearchRequest.Accept -> accept()
            is SearchRequest.Decline -> AppResult.Ok(Unit).also { asked.value = null }
            is SearchRequest.Stop -> mode.stop(request.target)
        }

    private suspend fun start(target: SubjectId?): AppResult<Unit> {
        val current = settings.settings.first()
        if (current[Defaults.CMD_SEARCH_MODE_EXPLAINED]) return mode.start(target)
        // Nobody has to read what something costs to know then that it is not possible.
        return mode.check(target).map {
            val duration = current[Defaults.CMD_SEARCH_MODE_MAX_DURATION_MIN].minutes
            asked.value = SearchQuestion(target, costs.ofSearch(target), duration)
        }
    }

    private suspend fun accept(): AppResult<Unit> {
        val question = asked.value ?: return AppResult.Ok(Unit)
        asked.value = null
        // If this fails, the only harm is that the app explains it again.
        settings.set(Defaults.CMD_SEARCH_MODE_EXPLAINED, true)
        return mode.start(question.target)
    }
}
