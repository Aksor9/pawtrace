package org.pawtrace.feature.map.animal

import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.command.CommandWait
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.CollarSignal
import org.pawtrace.core.domain.search.SignalTrend
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.map.Kira
import org.pawtrace.feature.map.Luna
import org.pawtrace.feature.map.Thor
import org.pawtrace.feature.map.searchedWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AnimalScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val now = Samples.START + 8.minutes
    private val here =
        UserPlace(
            UserLocation(Geodesy.destination(Samples.PLACE, 230.0, 1_350.0), now),
            UserPlaceSource.PHONE,
            2.seconds,
        )
    private val track =
        (0..12).runningFold(Geodesy.destination(Samples.PLACE, 200.0, 700.0)) { place, step ->
            Geodesy.destination(place, 20.0 + 25 * (step % 4) - 10 * (step % 3), 60.0)
        }

    private fun command(
        type: CommandType,
        vararg steps: CommandStatus,
        wait: CommandWait? = null,
    ): CommandReport {
        val queued = CommandRecord(CommandRecordId("$type"), Samples.NODE, type, CommandPriority.USER, now - 1.minutes)
        return CommandReport(steps.fold(queued) { record, next -> record.moveTo(next, now - 40.seconds) }, wait)
    }

    private fun capture(
        name: String,
        state: AnimalUiState,
        heading: Heading? = Heading(10.0),
    ) = capture(name) { AnimalScreen(state, {}, {}, {}, heading = { heading }) }

    private val duration: Duration = 30.minutes

    @Test
    fun loading() = capture("animal-loading", AnimalUiState.Loading)

    @Test
    fun answered() {
        val controls =
            CollarControls(
                Samples.NODE,
                position = command(CommandType.REQUEST_POSITION, CommandStatus.SENT, CommandStatus.ANSWERED),
                ring = command(CommandType.RING, wait = CommandWait.Budget(now + 12.seconds, maxPerMinute = 6)),
                restsUntil = now + 140.seconds,
                hasBuzzer = true,
            )
        val user = UserWhereabouts(LocationAvailability.AVAILABLE, here)
        val signal = CollarSignal.Direct(now - 12.seconds, rssi = -104, snr = -3.25f, level = 0.5f, SignalTrend.STEADY)
        val sight = AnimalSight(Luna.status, user, now, track, controls, signal = signal)
        capture("animal", AnimalUiState.Content(sight, trackDuration = duration))
    }

    @Test
    fun searching() {
        val user = UserWhereabouts(LocationAvailability.AVAILABLE, here)
        val status = Luna.status.searchedWith(IntervalStatus.CONFIRMED)
        val sight = AnimalSight(status, user, now, controls = CollarControls(Samples.NODE))
        capture("animal-searching", AnimalUiState.Content(sight))
    }

    @Test
    fun withoutAnswer() {
        val request = command(CommandType.REQUEST_POSITION, CommandStatus.SENT, CommandStatus.EXPIRED)
        val sight =
            AnimalSight(
                Kira.status.copy(isTrackerSuspect = true),
                UserWhereabouts(LocationAvailability.TURNED_OFF),
                now,
                controls = CollarControls(Samples.NODE, request),
            )
        val problem = AnimalProblem(AppError.Storage("write"), AnimalUiEvent.PositionRequested)
        capture("animal-no-answer", AnimalUiState.Content(sight, problem = problem))
    }

    @Test
    fun empty() {
        val user = UserWhereabouts(LocationAvailability.AVAILABLE, here)
        capture("animal-empty", AnimalUiState.Content(AnimalSight(Thor.status, user, now)))
    }
}
