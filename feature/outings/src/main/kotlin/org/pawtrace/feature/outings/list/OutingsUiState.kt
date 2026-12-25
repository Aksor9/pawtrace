package org.pawtrace.feature.outings.list

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import kotlin.time.Duration
import kotlin.time.Instant

@Immutable
data class OutingsUiState(
    val isLoading: Boolean = true,
    val now: Instant = Instant.DISTANT_PAST,
    val active: OutingItem? = null,
    /** Newest first. */
    val past: List<OutingItem> = emptyList(),
    val error: AppError? = null,
)

data class OutingItem(
    val outing: Outing,
    /** Of the animals that take part. */
    val names: List<String> = emptyList(),
) {
    /** Until [now], if it goes on. */
    fun durationAt(now: Instant): Duration = ((outing.endedAt ?: now) - outing.startedAt).coerceAtLeast(Duration.ZERO)
}

sealed interface OutingsUiEvent {
    /** The user is sure. */
    data object EndConfirmed : OutingsUiEvent
}

sealed interface OutingsUiEffect {
    data class ShowSummary(
        val id: OutingId,
    ) : OutingsUiEffect
}
