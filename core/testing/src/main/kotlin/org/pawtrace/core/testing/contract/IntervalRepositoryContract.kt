package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.repository.IntervalRepository
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val pending =
    IntervalState(Samples.NODE, IntervalProfile.SEARCH, TrackerIntervals(15, 5), requestedAt = Samples.START)

private val whole =
    pending.copy(
        status = IntervalStatus.DESYNCED,
        original = TrackerIntervals(60, 30),
        written = setOf(TrackerIntervals(30, 15), TrackerIntervals(15, 5)),
        hasSmartBroadcast = true,
        attempts = 3,
        attemptedAt = Samples.START + 1.seconds,
        confirmedAt = Samples.START + 2.seconds,
        failedAt = Samples.START + 3.seconds,
        expiresAt = Samples.START + 30.minutes,
    )

/** An implementation whose storage needs the nodes to exist must create [Samples.NODE] first. */
public val IntervalRepositoryContract: PortContract<IntervalRepository> =
    PortContract {
        case("a state is stored whole, and can be replaced") { repository ->
            assertNull(repository.find(Samples.NODE).assertOk())
            listOf(pending, whole, pending).forEach { state ->
                repository.save(state).assertOk()
                assertEquals(state, repository.find(Samples.NODE).assertOk())
                assertEquals(listOf(state), repository.states.first())
            }
        }
        case("a collar can be forgotten") { repository ->
            repository.save(whole).assertOk()
            repeat(2) { repository.forget(Samples.NODE).assertOk() }
            assertEquals(emptyList(), repository.states.first())
        }
    }
