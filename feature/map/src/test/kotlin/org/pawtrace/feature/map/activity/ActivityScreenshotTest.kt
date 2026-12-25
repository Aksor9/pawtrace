package org.pawtrace.feature.map.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.Climb
import org.pawtrace.core.domain.activity.DataQuality
import org.pawtrace.core.domain.activity.PeriodKind
import org.pawtrace.core.domain.activity.PeriodTotals
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.domain.activity.RoutePoint
import org.pawtrace.core.domain.activity.records
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.math.sin
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@Config(qualifiers = "w720dp-h2800dp-hdpi")
class ActivityScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val nala = Samples.subject("Nala")

    private fun capture(
        name: String,
        state: AnimalActivityUiState,
    ) = capture(name) { Box(Modifier.height(1_300.dp)) { ActivityTab(state, {}, {}, ::routeIn) } }

    /** Another shape for each outing, with a gap. */
    private suspend fun routeIn(outing: OutingId): ActivityRoute {
        val turn = outing.value.length
        val points =
            List(90) {
                val place =
                    Geodesy.destination(
                        Samples.PLACE,
                        it * (3.0 + turn % 3),
                        300 + 180 * sin(it / (4.0 + turn)),
                    )
                RoutePoint(Samples.START + it.minutes, place, it * 50.0, altitudeM = null, speedKmh = null)
            }
        return ActivityRoute(listOf(points.take(50), points.drop(58)))
    }

    private fun outing(
        name: String,
        daysAgo: Int,
        km: Double,
        gainM: Double,
        level: QualityLevel = QualityLevel.HIGH,
    ): AnimalOuting {
        val start = Samples.START - daysAgo.days
        val climb = Climb(gainM, gainM, 1_200.0, 1_200.0 + gainM)
        val quality = DataQuality(fixes = 400, level = level)
        return AnimalOuting(
            Outing(OutingId(name), name, start, start + 5.hours, setOf(nala.id)),
            ActivityStats(km * 1_000, 5.hours, 170.minutes, 2.9, 20 + km, climb, farthestM = km * 90, quality),
        )
    }

    @Test
    fun loading() = capture("activity-loading", AnimalActivityUiState.Loading)

    private val outings =
        listOf(
            outing("Ordesa", 2, km = 14.9, gainM = 640.0),
            outing("Peña Montañesa", 9, km = 8.3, gainM = 1_120.0, QualityLevel.LOW),
            outing("Pineta", 23, km = 11.2, gainM = 410.0),
        )

    private fun contentOf(
        kind: PeriodKind,
        starts: List<LocalDate>,
        chosen: Int,
    ): AnimalActivityUiState.Content {
        val kilometres = listOf(6.2, 0.0, 11.4, 8.0, 14.9, 3.1, 0.0, 9.7, 12.2, 11.2, 8.3, 23.2)
        val totals =
            starts.zip(kilometres.takeLast(starts.size)) { start, km ->
                val count = if (km > 0) 1 + (km / 12).toInt() else 0
                PeriodTotals(
                    start,
                    count,
                    km * 1_000,
                    (km * 21).toInt().minutes,
                    (km * 55).takeIf { km > 0 },
                    count / 2,
                )
            }
        val end = starts.last().plusDays(7)
        val periods =
            Periods(kind, totals, totals[chosen], end, totals.getOrNull(chosen + 1)?.start ?: end, starts.first())
        return AnimalActivityUiState.Content(nala, periods, outings.records(), outings)
    }

    @Test
    fun weeks() {
        val starts = List(12) { LocalDate.of(2025, 10, 13).plusWeeks(it.toLong()) }
        capture("activity-weeks", contentOf(PeriodKind.WEEK, starts, chosen = 11))
    }

    @Test
    fun months() {
        val starts = List(12) { LocalDate.of(2025, 2, 1).plusMonths(it.toLong()) }
        capture("activity-months", contentOf(PeriodKind.MONTH, starts, chosen = 4).copy(outings = outings.take(1)))
    }

    @Test
    fun empty() {
        val starts = List(5) { LocalDate.of(2022 + it, 1, 1) }
        capture("activity-empty", contentOf(PeriodKind.YEAR, starts, 4).copy(outings = emptyList()))
    }
}
