package org.pawtrace.feature.outings.range

import androidx.compose.runtime.Immutable
import org.pawtrace.core.domain.range.HeardAt
import org.pawtrace.core.domain.range.RangeTest
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.Subject

sealed interface RangeUiState {
    data object Loading : RangeUiState

    /** There is no outing yet, so it says how to make a test. */
    data object Empty : RangeUiState

    @Immutable
    data class Content(
        val outing: Outing,
        /** All those of the outing, first the one that was heard more times. */
        val animals: List<RangeOf>,
        val units: Units = Units.METRIC,
        val regions: List<OfflineRegion> = emptyList(),
    ) : RangeUiState
}

/** What the test says about the collar of an animal. */
@Immutable
data class RangeOf(
    val subject: Subject,
    val test: RangeTest,
    /** `null` if nothing was heard from the collar itself. */
    val charts: RangeCharts?,
)

/** Whose places the dots of the map are. */
enum class RangePlace(
    internal val of: (HeardAt) -> LatLonE7,
) {
    COLLAR({ it.collar }),
    USER({ it.user }),
    ;

    internal companion object {
        /** Those of who moved the most, because the others are all together when the collar stays in one place. */
        fun mostUseful(test: RangeTest): RangePlace =
            entries.maxBy { place ->
                val start = test.heard.firstOrNull()?.let(place.of)
                test.heard.maxOfOrNull { Geodesy.distanceM(start ?: place.of(it), place.of(it)) } ?: 0.0
            }
    }
}
