package org.pawtrace.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.chart.Bar
import org.pawtrace.core.designsystem.chart.BarChart
import org.pawtrace.core.designsystem.chart.ChartSamples
import org.pawtrace.core.designsystem.chart.TimeChart
import org.pawtrace.core.designsystem.chart.ValueScale
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.BigNumber
import org.pawtrace.core.designsystem.component.BigNumberSize
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.FreshnessBadge
import org.pawtrace.core.designsystem.component.OutingModeQuestionText
import org.pawtrace.core.designsystem.component.SearchBanner
import org.pawtrace.core.designsystem.component.SearchQuestionText
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.StatusChip
import org.pawtrace.core.designsystem.component.StatusTone
import org.pawtrace.core.designsystem.component.SubjectRow
import org.pawtrace.core.designsystem.component.SubjectRowState
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.designsystem.testing.SearchSamples
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class ComponentScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    @Composable
    private fun Samples(content: @Composable () -> Unit) =
        Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) { content() }

    @Test
    fun `status chip`() =
        capture("status-chip") {
            Samples {
                StatusChip("Heltec", painterResource(R.drawable.ic_signal), StatusTone.GOOD, onClick = {})
                StatusChip("Reconnecting", painterResource(R.drawable.ic_signal_off), StatusTone.WARNING, onClick = {})
                StatusChip("Bluetooth is off", painterResource(R.drawable.ic_warning), StatusTone.CRITICAL)
                StatusChip("1 h 20 min", painterResource(R.drawable.ic_paw), StatusTone.NEUTRAL)
            }
        }

    @Test
    fun `freshness badge`() =
        capture("freshness-badge") {
            Samples { Freshness.entries.forEach { FreshnessBadge(it) } }
        }

    @Test
    fun `subject row`() =
        capture("subject-row") {
            Column {
                val search =
                    IntervalState(NodeNum(1), IntervalProfile.SEARCH, TrackerIntervals(15, 5), Instant.DISTANT_PAST)
                val luna = SubjectRowState("Luna", Color(0xFFE07A5F), Freshness.LIVE, 12.seconds, "320 m", 40f, 82)
                SubjectRow(luna.copy(intervals = search), onClick = {})
                val nala = luna.copy(name = "Nala", color = Color(0xFFF2CC8F), distance = "1.2 km", bearingDeg = 200f)
                SubjectRow(
                    nala.copy(freshness = Freshness.STALE, age = 75.minutes, batteryPct = 9, isBatteryLow = true),
                    onClick = {},
                )
                val lost =
                    SubjectRowState(
                        "Bimba",
                        Color(0xFF3D5A80),
                        Freshness.LOST,
                        2.days,
                        "14.8 km",
                        280f,
                        isTrackerSuspect = true,
                    )
                SubjectRow(lost, onClick = {}, icon = painterResource(R.drawable.ic_paw))
                SubjectRow(
                    SubjectRowState(
                        "A name as long as a day in May",
                        Color.White,
                        Freshness.NO_DATA,
                        intervals = search.copy(failedAt = Instant.DISTANT_PAST),
                    ),
                    onClick = {},
                )
            }
        }

    @Test
    fun `time chart`() =
        capture("time-chart") {
            Samples {
                val climb = ChartSamples.climb
                TimeChart(climb, PawTraceTheme.subjectColor(Color(0xFF4A7BB5)), "", cursor = { climb.lines[0][30] })
                TimeChart(climb.copy(scale = ValueScale(0.0, 1_600.0, 400.0)), MaterialTheme.colorScheme.outline, "")
            }
        }

    @Test
    fun `bar chart`() =
        capture("bar-chart") {
            Samples {
                val values = listOf(3.2, 0.0, 12.4, 8.0, 14.9, 1.1, 0.0, 9.7, 12.2, 0.4, 8.3, 6.0)
                val bars = values.mapIndexed { index, value -> Bar(value, "JFMAMJJASOND"[index].toString()) }
                val scale = ValueScale.of(values, minSpan = 1.0, fromZero = true)
                BarChart(bars, scale, chosen = 4, PawTraceTheme.subjectColor(Color(0xFF4A7BB5)), "")
                val years = listOf(Bar(0.0, "2025"), Bar(412.0, "2026"))
                BarChart(years, ValueScale.of(listOf(412.0), 1.0, true), 1, MaterialTheme.colorScheme.outline, "")
            }
        }

    @Test
    fun `search banner`() =
        capture("search-banner") {
            Samples {
                val outOfSync = SearchSamples.search(IntervalStatus.PENDING).copy(failedAt = SearchSamples.now)
                listOf(
                    SearchSamples.search(IntervalStatus.PENDING),
                    SearchSamples.search(IntervalStatus.CONFIRMED),
                    outOfSync,
                ).forEach { SearchBanner(SearchSamples.status(it), onStop = {}) }
            }
        }

    @Test
    fun `search question`() = capture("search-question") { SearchQuestionText(SearchSamples.question) {} }

    @Test
    fun `search question over the limit`() =
        capture("search-question-over") {
            SearchQuestionText(SearchSamples.question.copy(target = null, cost = SearchSamples.ofThreeOverTheLimit)) {}
        }

    @Test
    fun `outing mode question`() =
        capture("outing-mode-question") { OutingModeQuestionText(SearchSamples.outingCost) {} }

    @Test
    fun `big number`() =
        capture("big-number") {
            Samples {
                BigNumber("Distance", "1,240", "m", size = BigNumberSize.NAVIGATION)
                BigNumber("Height difference", "+85", "m")
            }
        }

    @Test
    fun `large action button`() =
        capture("action-button-large") {
            Samples {
                val search = painterResource(R.drawable.ic_locate)
                ActionButtonLarge("Turn on search", {}, Modifier.fillMaxWidth(), search, urgent = true)
                ActionButtonLarge("Navigate", {}, Modifier.fillMaxWidth())
                ActionButtonLarge("Request position", {}, Modifier.fillMaxWidth(), enabled = false)
            }
        }

    @Test
    fun `empty state`() =
        capture("empty-state") {
            EmptyState("No animals yet", "Add the first one and choose the collar that it wears.") {
                ActionButtonLarge("Add an animal", {})
            }
        }

    @Test
    fun `error state`() = capture("error-state") { ErrorState(AppError.NotConnected, onAction = {}) }

    @Test
    fun `skeleton list`() = capture("skeleton-list") { SkeletonList() }
}
