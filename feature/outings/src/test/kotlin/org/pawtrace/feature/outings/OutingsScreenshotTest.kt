package org.pawtrace.feature.outings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.format.METERS_PER_KILOMETER
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.Climb
import org.pawtrace.core.domain.activity.DataQuality
import org.pawtrace.core.domain.activity.OutingRoutes
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.domain.activity.ReplayPlace
import org.pawtrace.core.domain.activity.RoutePoint
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.outing.AnimalCheck
import org.pawtrace.core.domain.outing.AnimalSummary
import org.pawtrace.core.domain.outing.Checklist
import org.pawtrace.core.domain.outing.GatewayCheck
import org.pawtrace.core.domain.outing.LocationCheck
import org.pawtrace.core.domain.outing.MapCheck
import org.pawtrace.core.domain.outing.MapCoverage
import org.pawtrace.core.domain.outing.NotificationCheck
import org.pawtrace.core.domain.outing.OutingAlert
import org.pawtrace.core.domain.outing.OutingModeCheck
import org.pawtrace.core.domain.outing.OutingSummary
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.tracking.Battery
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.LastPosition
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.TrackerStatus
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.geo.towards
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Subject
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.card.CardProgress
import org.pawtrace.feature.outings.card.CardScreen
import org.pawtrace.feature.outings.card.CardUiState
import org.pawtrace.feature.outings.edit.EditOutingScreen
import org.pawtrace.feature.outings.edit.EditOutingUiState
import org.pawtrace.feature.outings.edit.OutingDraft
import org.pawtrace.feature.outings.list.OutingItem
import org.pawtrace.feature.outings.list.OutingsScreen
import org.pawtrace.feature.outings.list.OutingsUiState
import org.pawtrace.feature.outings.replay.ReplayAnimal
import org.pawtrace.feature.outings.replay.ReplayScreen
import org.pawtrace.feature.outings.replay.ReplaySpeed
import org.pawtrace.feature.outings.replay.ReplayUiState
import org.pawtrace.feature.outings.route.OutingMap
import org.pawtrace.feature.outings.start.NewOutingScreen
import org.pawtrace.feature.outings.start.NewOutingUiState
import org.pawtrace.feature.outings.summary.Compared
import org.pawtrace.feature.outings.summary.Comparison
import org.pawtrace.feature.outings.summary.SummaryScreen
import org.pawtrace.feature.outings.summary.SummaryUiState
import org.pawtrace.feature.outings.walk.WalkCharts
import org.pawtrace.feature.outings.walk.WalkScreen
import org.pawtrace.feature.outings.walk.WalkUiState
import org.robolectric.annotation.Config
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class OutingsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val nala = Samples.subject("Nala")
    private val bimba = Samples.subject("Bimba")
    private val kira = Samples.subject("Kira")
    private val now = Samples.START + 4.hours
    private val names = listOf("Bimba", "Nala")
    private val ended =
        Outing(OutingId("1"), "Ordesa", Samples.START, Samples.START + 255.minutes, setOf(nala.id, bimba.id))
    private val active = ended.copy(id = OutingId("2"), name = "Peña Montañesa", endedAt = null)

    // The list

    private fun captureList(
        name: String,
        state: OutingsUiState,
    ) = capture(name) { OutingsScreen(state, OutingsLinks({}, {}, {}), {}, Modifier.height(640.dp)) }

    @Test
    fun outingsLoading() = captureList("outings-loading", OutingsUiState())

    @Test
    fun outingsEmpty() = captureList("outings-empty", OutingsUiState(isLoading = false))

    @Test
    fun outings() {
        val older = ended.copy(id = OutingId("3"), name = "Pineta", startedAt = Samples.START - 7.days)
        val past = listOf(OutingItem(ended, names), OutingItem(older.copy(endedAt = Samples.START - 6.9.days), names))
        captureList("outings", OutingsUiState(isLoading = false, now, past = past))
    }

    @Test
    fun outingsActive() =
        captureList(
            "outings-active",
            OutingsUiState(
                isLoading = false,
                now,
                active = OutingItem(active, names),
                past = listOf(OutingItem(ended.copy(startedAt = Samples.START + 1.hours), names)),
                error = AppError.Storage(""),
            ),
        )

    // The checks

    private val target = GatewayTarget.Simulated("walk")
    private val connected =
        GatewayStatus(ConnectionState.Ready(target, GatewayInfo(NodeNum(9), "2.7.0")), Battery(92, isLow = false))

    private fun animal(
        subject: Subject,
        freshness: Freshness,
        age: Duration,
        battery: Battery?,
        isHeard: Boolean = true,
        position: LastPosition = LastPosition(Samples.fix(minute = 0), age, PositionUncertainty.Unknown()),
        outingMode: OutingModeCheck = OutingModeCheck(isOn = false, 30.seconds),
    ) = AnimalCheck(
        SubjectStatus(
            subject,
            freshness,
            position,
            battery,
            tracker = TrackerStatus(position, freshness, isHeard),
        ),
        outingMode,
    )

    private val ready =
        Checklist(
            GatewayCheck(connected),
            listOf(animal(nala, Freshness.LIVE, 20.seconds, Battery(80, isLow = false))),
            MapCheck(MapCoverage.HERE),
            LocationCheck(UserWhereabouts(LocationAvailability.AVAILABLE)),
            NotificationCheck(NotificationAccess()),
        )

    private fun captureNew(
        name: String,
        state: NewOutingUiState,
    ) = capture(name) {
        val links = NewOutingLinks({}, {}, {}, {}, {})
        NewOutingScreen(state.copy(today = Samples.START, previous = "0"), {}, links, {}, {}, Modifier.height(1_100.dp))
    }

    @Test
    fun newLoading() = captureNew("new-loading", NewOutingUiState())

    @Test
    fun newReady() = captureNew("new-ready", NewOutingUiState(ready, setOf(nala.id)))

    @Test
    fun newFaster() {
        val fast = ready.animals.single().copy(outingMode = OutingModeCheck(isOn = true, 30.seconds))
        val limited =
            animal(
                bimba,
                Freshness.LIVE,
                50.seconds,
                Battery(74, isLow = false),
                outingMode = OutingModeCheck(isOn = false, 30.seconds, isChannelPublic = true),
            ).copy(missingDetails = setOf(PositionFlag.ALTITUDE, PositionFlag.DOP))
        captureNew(
            "new-faster",
            NewOutingUiState(ready.copy(animals = listOf(limited, fast)), setOf(nala.id, bimba.id)),
        )
    }

    @Test
    fun newMissing() {
        val animals =
            listOf(
                animal(bimba, Freshness.STALE, 190.minutes, Battery(12, isLow = true)),
                animal(kira, Freshness.STALE, 26.hours, Battery(60, isLow = false), isHeard = false),
                animal(nala, Freshness.LIVE, 20.seconds, battery = null),
            )
        val checklist =
            Checklist(
                GatewayCheck(GatewayStatus(ConnectionState.Idle)),
                animals,
                MapCheck(MapCoverage.ELSEWHERE),
                LocationCheck(UserWhereabouts(LocationAvailability.NO_PERMISSION)),
                NotificationCheck(NotificationAccess(Severity.entries.toSet())),
            )
        captureNew("new-missing", NewOutingUiState(checklist, setOf(nala.id, bimba.id, kira.id)))
    }

    @Test
    fun newEmpty() =
        captureNew(
            "new-empty",
            NewOutingUiState(ready.copy(animals = emptyList()), error = AppError.OutingInProgress),
        )

    // The summary

    private fun captureSummary(
        name: String,
        state: SummaryUiState,
        height: Dp = 1_200.dp,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            SummaryScreen(state, SummaryLinks({}, {}, {}, {}, {}, {}, {}), {}, Modifier.height(height))
        }
    }

    @Test
    fun summaryLoading() = captureSummary("summary-loading", SummaryUiState.Loading)

    private val walk =
        ActivityStats(
            distanceM = 8_340.0,
            duration = 250.minutes,
            movingTime = 170.minutes,
            movingSpeedKmh = 2.9,
            maxSpeedKmh = 21.6,
            climb = Climb(gainM = 640.0, lossM = 655.0, lowestM = 1_240.0, highestM = 1_790.0),
            farthestM = 1_240.0,
            quality = DataQuality(412, 36.seconds, gaps = 1, 10.minutes, coveragePct = 90, QualityLevel.MEDIUM),
        )

    /** All of it, although no phone is so long. */
    @Test
    @Config(qualifiers = "w720dp-h4000dp-hdpi")
    fun summary() {
        val far =
            AlertEvent(
                AlertEventId("1"),
                RuleId("leash"),
                Severity.CRITICAL,
                Samples.START + 1.hours,
                nala.id,
                details = AlertDetails.Distance(distanceM = 1_200, limitM = 300),
            )
        val summary =
            OutingSummary(
                ended.copy(
                    notes = "Fog until noon",
                    cut = OutingCut(Samples.START + 15.minutes, subjects = setOf(kira.id)),
                ),
                255.minutes,
                listOf(
                    AnimalSummary(bimba, ActivityStats()),
                    AnimalSummary(kira, stats = null, isLeftOut = true),
                    AnimalSummary(nala, walk),
                ),
                walk.copy(distanceM = 6_210.0, movingSpeedKmh = 2.8, maxSpeedKmh = 5.4, farthestM = null),
                listOf(OutingAlert(far, "Nala")),
            )
        captureSummary("summary", SummaryUiState.Content(summary, now), height = 2_000.dp)
    }

    /** Four of them do not fit on a phone: the last ones are to the side. */
    @Test
    fun comparison() {
        val runner = walk.copy(distanceM = 14_920.0, movingSpeedKmh = 5.1, maxSpeedKmh = 38.4, farthestM = 2_310.0)
        val flat = walk.copy(climb = null, movingSpeedKmh = null)
        val all = listOf(Compared("Bimba", runner), Compared("Nala", walk), Compared("You", flat))
        capture("comparison") {
            Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Large)) {
                Comparison(all, Units.METRIC)
                Comparison(all + Compared("Kira", walk), Units.IMPERIAL)
            }
        }
    }

    // The way of each one

    private fun captureWalk(
        name: String,
        state: WalkUiState,
        start: Instant? = null,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            WalkScreen(state, {}, Modifier.height(1_100.dp), start)
        }
    }

    @Test
    fun walkLoading() = captureWalk("walk-loading", WalkUiState.Loading)

    /** Four hours with twenty minutes without signal. */
    private val way =
        ActivityRoute(
            List(240) { minute ->
                val hill = 1_400 + 380 * sin(minute / 80.0) + 12 * sin(minute / 3.0)
                val speed = 3 + 2.4 * sin(minute / 7.0) + if (minute in 60..64) 14 else 0
                val place = Geodesy.destination(Samples.PLACE, minute * 1.0, minute * 9.0)
                RoutePoint(Samples.START + minute.minutes, place, minute * 34.0, hill, speed)
            }.let { listOf(it.take(130), it.drop(150)) },
        )

    private fun contentOf(route: ActivityRoute) =
        WalkUiState.Content(nala, route, WalkCharts.of(route, Units.METRIC), route.splits(METERS_PER_KILOMETER))

    @Test
    fun walk() = captureWalk("walk", contentOf(way))

    @Test
    fun walkMoment() = captureWalk("walk-moment", contentOf(way), Samples.START + 62.minutes)

    @Test
    fun walkFlat() {
        val flat = ActivityRoute(way.legs.map { leg -> leg.map { it.copy(altitudeM = null) } })
        captureWalk("walk-flat", contentOf(flat).copy(subject = null))
    }

    @Test
    fun walkEmpty() = captureWalk("walk-empty", contentOf(ActivityRoute(emptyList())))

    // The outing again

    private fun captureReplay(
        name: String,
        state: ReplayUiState,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            ReplayScreen(state, {}, ReplayLinks({}, {}), Modifier.height(1_300.dp))
        }
    }

    @Test
    fun replayLoading() = captureReplay("replay-loading", ReplayUiState.Loading)

    private fun replayOf(moment: Duration): ReplayUiState.Content {
        val whole = Samples.START..Samples.START + 4.hours

        fun placeOf(
            minute: Int,
            freshness: Freshness,
        ) = way.points.last { it.time <= Samples.START + minute.minutes }.let {
            ReplayPlace(it, Samples.START + moment - it.time, freshness)
        }
        val last = moment.inWholeMinutes.toInt() - 1
        return ReplayUiState.Content(
            listOf(
                ReplayAnimal(nala, place = placeOf(last, Freshness.LIVE), fromUserM = 742.0),
                ReplayAnimal(Samples.subject("Bimba"), place = placeOf(60, Freshness.STALE), fromUserM = 1_340.0),
                ReplayAnimal(Samples.subject("Kira"), isShown = false),
            ),
            OutingRoutes(mapOf(nala.id to way)),
            user = Samples.PLACE,
            whole = whole,
            part = whole,
            moment = Samples.START + moment,
            speed = ReplaySpeed(60, canBeSlower = true, canBeFaster = true),
        )
    }

    @Test
    fun replay() = captureReplay("replay", replayOf(101.minutes).copy(isPlaying = true))

    @Test
    fun replayPart() {
        val part = Samples.START + 1.hours..Samples.START + 130.minutes
        val fastest = ReplaySpeed(960, canBeSlower = true)
        captureReplay("replay-part", replayOf(130.minutes).copy(part = part, speed = fastest, user = null))
    }

    // The image

    private fun captureCard(
        name: String,
        state: CardUiState,
    ) = capture(name) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            CardScreen(state, {}, {}, {}, Modifier.height(900.dp))
        }
    }

    @Test
    fun cardLoading() = captureCard("card-loading", CardUiState.Loading)

    @Test
    fun card() {
        val yellow = bimba.copy(color = ColorArgb(0xFF2F6DB5))
        val other =
            ActivityRoute(listOf(way.legs.first().map { it.copy(position = it.position.towards(Samples.PLACE, 0.4)) }))
        val flat = walk.copy(climb = null, distanceM = 14_920.0)
        val animals = listOf(AnimalSummary(yellow, flat), AnimalSummary(nala, walk))
        val summary = OutingSummary(ended, 255.minutes, animals)
        val routes = OutingRoutes(mapOf(nala.id to way, yellow.id to other))
        captureCard("card", CardUiState.Content(summary, OutingMap(routes), progress = CardProgress.Saved("")))
    }

    @Test
    fun cardFailed() {
        val summary = OutingSummary(ended, 255.minutes, listOf(AnimalSummary(nala, walk)))
        val map = OutingMap(OutingRoutes(emptyMap()))
        captureCard(
            "card-failed",
            CardUiState.Content(summary, map, progress = CardProgress.Failed(AppError.Storage(""))),
        )
    }

    // Its changes

    private fun captureEdit(
        name: String,
        state: EditOutingUiState,
    ) = capture(name) { EditOutingScreen(state, {}, {}, Modifier.height(1_000.dp)) }

    @Test
    fun editLoading() = captureEdit("edit-loading", EditOutingUiState.Loading)

    private val edited =
        EditOutingUiState.Content(
            ended,
            listOf(bimba, nala),
            OutingDraft(notes = "Fog until noon", early = "15", leftOut = setOf(bimba.id.value)),
            end = Samples.START + 255.minutes,
        )

    @Test
    fun edit() = captureEdit("edit", edited)

    @Test
    fun editWrong() {
        val draft = OutingDraft(name = "", early = "200", late = "55")
        captureEdit("edit-wrong", edited.copy(draft = draft, error = AppError.Storage("")))
    }

    @Test
    fun summaryActive() {
        val quality = DataQuality(25, 4.minutes, gaps = 2, 40.minutes, coveragePct = 38, QualityLevel.LOW)
        val stats = ActivityStats(620.0, 90.minutes, 20.minutes, 1.8, 3.1, farthestM = 310.0, quality = quality)
        val summary = OutingSummary(active, 4.hours, listOf(AnimalSummary(nala, stats)), interruption = 25.minutes)
        captureSummary("summary-active", SummaryUiState.Content(summary, now, error = AppError.Storage("")))
    }
}
