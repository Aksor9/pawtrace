package org.pawtrace.feature.outings

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.activity.Route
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
import org.pawtrace.core.domain.tracking.Battery
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.LastPosition
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.TrackerStatus
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Subject
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.list.OutingItem
import org.pawtrace.feature.outings.list.OutingsScreen
import org.pawtrace.feature.outings.list.OutingsUiState
import org.pawtrace.feature.outings.start.NewOutingScreen
import org.pawtrace.feature.outings.start.NewOutingUiState
import org.pawtrace.feature.outings.summary.SummaryScreen
import org.pawtrace.feature.outings.summary.SummaryUiState
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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
    ) = capture(name) { SummaryScreen(state, {}, {}, {}, Modifier.height(900.dp)) }

    @Test
    fun summaryLoading() = captureSummary("summary-loading", SummaryUiState.Loading)

    @Test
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
                ended,
                255.minutes,
                listOf(
                    AnimalSummary(bimba, Route(), farthestM = null),
                    AnimalSummary(nala, Route(8_340.0, 412, 36.seconds, 230.minutes), 1_240.0, coveragePct = 90),
                ),
                listOf(OutingAlert(far, "Nala")),
            )
        captureSummary("summary", SummaryUiState.Content(summary, now))
    }

    @Test
    fun summaryActive() {
        val animals = listOf(AnimalSummary(nala, Route(620.0, 25, 4.minutes, 90.minutes), 310.0, coveragePct = 38))
        val summary = OutingSummary(active, 4.hours, animals, interruption = 25.minutes)
        captureSummary("summary-active", SummaryUiState.Content(summary, now))
    }
}
