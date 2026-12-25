package org.pawtrace.feature.map.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import org.pawtrace.core.designsystem.chart.Bar
import org.pawtrace.core.designsystem.chart.BarChart
import org.pawtrace.core.designsystem.chart.ValueScale
import org.pawtrace.core.designsystem.component.BigNumber
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.format.METERS_PER_KILOMETER
import org.pawtrace.core.designsystem.format.METERS_PER_MILE
import org.pawtrace.core.designsystem.format.altitudeText
import org.pawtrace.core.designsystem.format.daysText
import org.pawtrace.core.designsystem.format.distanceQuantity
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.monthText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.activity.PeriodKind
import org.pawtrace.core.domain.activity.PeriodTotals
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.map.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.pawtrace.core.designsystem.R as DesignR

/** All that the animal did in a week, a month or a year, next to the others. */
@Composable
internal fun PeriodCard(
    periods: Periods,
    color: Color,
    units: Units,
    onEvent: (AnimalActivityUiEvent) -> Unit,
) = Column(Modifier.inset(), Arrangement.spacedBy(Spacing.Medium)) {
    val choose = { start: LocalDate -> onEvent(AnimalActivityUiEvent.PeriodChosen(start)) }
    OneOf(PeriodKind.entries, periods.kind, label = { stringResource(it.label) }) {
        onEvent(AnimalActivityUiEvent.KindChosen(it))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Step(R.string.activity_before, periods.before, choose)
        Text(
            periods.kind.text(periods.chosen.start, periods.chosenEnd),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Step(R.string.activity_after, periods.after, choose, isForward = true)
    }
    Totals(periods.chosen, units)
    Chart(periods, color, units, choose)
}

private val PeriodKind.label
    get() =
        when (this) {
            PeriodKind.WEEK -> R.string.activity_week
            PeriodKind.MONTH -> R.string.activity_month
            PeriodKind.YEAR -> R.string.activity_year
        }

@Composable
private fun PeriodKind.text(
    start: LocalDate,
    end: LocalDate,
): String {
    val context = LocalContext.current
    return when (this) {
        PeriodKind.WEEK -> context.daysText(start, end)
        PeriodKind.MONTH -> context.monthText(start)
        PeriodKind.YEAR -> "${start.year}"
    }
}

@Composable
private fun Step(
    name: Int,
    start: LocalDate?,
    onChoose: (LocalDate) -> Unit,
    isForward: Boolean = false,
) = IconButton({ start?.let(onChoose) }, Modifier.size(TouchTarget.Minimum), enabled = start != null) {
    val direction = if (isForward) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier
    Icon(painterResource(DesignR.drawable.ic_back), stringResource(name), direction)
}

@Composable
private fun Totals(
    totals: PeriodTotals,
    units: Units,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
        verticalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        val distance = distanceQuantity(totals.distanceM, units, LocalConfiguration.current.locales[0])
        BigNumber(stringResource(R.string.activity_distance), distance.value, stringResource(distance.unit))
        BigNumber(stringResource(R.string.activity_outings), "${totals.outings}", unit = "")
        BigNumber(stringResource(R.string.activity_moving), durationText(totals.movingTime), unit = "")
        totals.gainM?.let { BigNumber(stringResource(R.string.activity_gain), altitudeText(it, units), unit = "") }
    }
    if (totals.poorOutings > 0) {
        Notice(pluralStringResource(R.plurals.activity_poor, totals.poorOutings, totals.poorOutings))
    }
}

/** Of the distance, because it is what everybody understands. */
@Composable
private fun Chart(
    periods: Periods,
    color: Color,
    units: Units,
    onChoose: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val shown = periods.shown
    val bars = remember(shown, units, locale) { shown.toBars(periods.kind, units, locale) }
    val scale = remember(bars) { ValueScale.of(bars.map { it.value }, minSpan = 1.0, fromZero = true) }
    val best = shown.withIndex().maxBy { (_, totals) -> totals.distanceM }
    val whole = LocalContext.current.daysText(shown.first().start, periods.shownEnd)
    val description =
        if (best.value.distanceM > 0) {
            val end = shown.getOrNull(best.index + 1)?.start ?: periods.shownEnd
            val name = periods.kind.text(best.value.start, end)
            stringResource(R.string.activity_chart, whole, distanceText(best.value.distanceM, units), name)
        } else {
            stringResource(R.string.activity_chart_empty, whole)
        }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        val unit = if (units == Units.METRIC) R.string.activity_kilometres else R.string.activity_miles
        Text(
            stringResource(unit),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
        BarChart(bars, scale, shown.indexOf(periods.chosen), PawTraceTheme.subjectColor(color), description) {
            onChoose(shown[it].start)
        }
    }
}

private fun List<PeriodTotals>.toBars(
    kind: PeriodKind,
    units: Units,
    locale: Locale,
): List<Bar> {
    val meters = if (units == Units.METRIC) METERS_PER_KILOMETER else METERS_PER_MILE
    // The letter of the month, because the whole name does not fit.
    val month = DateTimeFormatter.ofPattern(if (kind == PeriodKind.WEEK) "LLL" else "LLLLL", locale)
    return mapIndexed { index, totals ->
        val start = totals.start
        val label =
            when (kind) {
                // Those of a month share its name.
                PeriodKind.WEEK -> {
                    month
                        .format(
                            start,
                        ).takeIf { index > 0 && this[index - 1].start.month != start.month }
                }

                PeriodKind.MONTH -> {
                    month.format(start)
                }

                PeriodKind.YEAR -> {
                    "${start.year}"
                }
            }
        Bar(totals.distanceM / meters, label)
    }
}

/** The rows of the lists go from side to side. */
internal fun Modifier.inset() = padding(horizontal = Spacing.Medium, vertical = Spacing.Small)
