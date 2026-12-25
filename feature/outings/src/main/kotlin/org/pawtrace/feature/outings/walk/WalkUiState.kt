package org.pawtrace.feature.outings.walk

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.Split
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Subject

sealed interface WalkUiState {
    data object Loading : WalkUiState

    /** The way of one of those that went to the outing. */
    @Immutable
    data class Content(
        /** `null` if it is the user. */
        val subject: Subject?,
        val route: ActivityRoute,
        val charts: WalkCharts,
        /** Of a kilometre or a mile each one. */
        val splits: List<Split>,
        /** That of the user, to see it under that of the animal. */
        val userRoute: ActivityRoute? = null,
        val units: Units = Units.METRIC,
        val regions: List<OfflineRegion> = emptyList(),
    ) : WalkUiState
}

sealed interface WalkUiEffect {
    /** The outing does not exist any more, or the animal does not count in it. */
    data object Close : WalkUiEffect
}
