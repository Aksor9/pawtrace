package org.pawtrace.feature.navigate

import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.device.Compass
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.CollarSignal
import org.pawtrace.core.domain.search.SearchAdvice
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.model.Heading
import org.pawtrace.core.testing.contract.Samples
import kotlin.time.Duration.Companion.seconds

class NavigateScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private fun capture(
        name: String,
        state: NavigateUiState,
        compass: Compass = Compass.Steady(Heading(10.0)),
    ) = capture(name) { NavigateScreen(state, {}, {}) { compass } }

    @Test
    fun loading() = capture("navigate-loading", NavigateUiState.Loading)

    @Test
    fun onTheWay() = capture("navigate", NavigateUiState.Content(Heard))

    @Test
    fun searching() = capture("navigate-searching", NavigateUiState.Content(Searched))

    @Test
    fun silent() = capture("navigate-silent", NavigateUiState.Content(Silent), Compass.Frozen(Heading(10.0)))

    @Test
    fun there() {
        val sight =
            Heard.copy(
                user = userAt(9.0),
                signal = CollarSignal.Direct(Now - 12.seconds, rssi = -61, snr = 9.75f, level = 1f),
                isThere = true,
                advice = listOf(SearchAdvice.RING, SearchAdvice.FOLLOW_SIGNAL, SearchAdvice.LOOK_AROUND),
            )
        capture("navigate-there", NavigateUiState.Content(sight, isFound = false))
    }

    @Test
    fun problem() {
        val problem = NavigateProblem(AppError.Storage("write"), NavigateUiEvent.Found)
        val sight = Heard.copy(advice = listOf(SearchAdvice.CONNECT), isConnected = false)
        capture("navigate-error", NavigateUiState.Content(sight, isFound = true, problem = problem), Compass.Missing)
    }

    @Test
    fun empty() {
        val sight =
            AnimalSight(
                SubjectStatus(Samples.subject("Luna"), Freshness.NO_DATA),
                userAt(340.0),
                Now,
                controls = CollarControls(Samples.NODE),
                isConnected = true,
                advice = listOf(SearchAdvice.CLIMB),
            )
        capture("navigate-empty", NavigateUiState.Content(sight))
    }
}
