package org.pawtrace.core.designsystem.testing

import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.BatteryCost
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.search.RadioCost
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A search in each of its states, for the tests of the screens that show it. */
object SearchSamples {
    val now = Instant.parse("2026-01-15T14:32:00Z")
    val left = 28.minutes
    val luna = Subject(SubjectId("luna"), "Luna", SpeciesId("dog"), ColorArgb(0xFFE0_7A5F), "dog")
    private val collar = NodeNum(7)

    /** With the parameters of `LONG_FAST` in Europe, and the battery of a T1000-E. */
    val question =
        SearchQuestion(
            luna.id,
            FasterCost(
                15.seconds,
                RadioCost(722.944.milliseconds, share = 0.0482, total = 0.0482, limit = 0.1),
                BatteryCost(usual = 46.hours, faster = 23.4.hours),
            ),
            30.minutes,
        )

    /** The same collar during an outing. */
    val outingCost =
        FasterCost(
            30.seconds,
            RadioCost(722.944.milliseconds, share = 0.0241, total = 0.0241, limit = 0.1),
            BatteryCost(usual = 46.hours, faster = 23.5.hours),
        )

    /** In the slowest preset. */
    val ofThreeOverTheLimit =
        FasterCost(
            15.seconds,
            RadioCost(4.37.seconds, share = 0.2913, total = 0.874, limit = 0.1),
            BatteryCost(usual = 12.8.hours, faster = 40.minutes),
        )

    fun search(status: IntervalStatus): IntervalState =
        IntervalState(collar, IntervalProfile.SEARCH, TrackerIntervals(15, 5), now - 2.minutes, status)

    fun status(
        intervals: IntervalState?,
        left: Duration? = this.left,
    ): SubjectStatus =
        SubjectStatus(luna, Freshness.LIVE, intervals = intervals, searchLeft = left.takeIf { intervals != null })

    fun sight(
        intervals: IntervalState? = null,
        left: Duration? = this.left,
    ): AnimalSight =
        AnimalSight(
            status(intervals, left),
            UserWhereabouts(LocationAvailability.AVAILABLE),
            now,
            controls = CollarControls(collar),
        )
}
