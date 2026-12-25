package org.pawtrace.core.domain.interval

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.domain.mesh.TrackerIntervals
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/**
 * An outing and a search that overlap in every possible order, with a collar that does not always hear and is not
 * always heard. In the end, it always has its own intervals (RF-ACT-07).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OutingAndSearchTest {
    private enum class Step { OUTING_STARTS, OUTING_ENDS, SEARCH_STARTS, SEARCH_ENDS }

    private val orders: List<List<Step>> =
        permutations(Step.entries).filter { order ->
            order.indexOf(Step.OUTING_STARTS) < order.indexOf(Step.OUTING_ENDS) &&
                order.indexOf(Step.SEARCH_STARTS) < order.indexOf(Step.SEARCH_ENDS)
        }

    private fun <T> permutations(all: List<T>): List<List<T>> =
        if (all.isEmpty()) listOf(all) else all.flatMap { one -> permutations(all - one).map { listOf(one) + it } }

    /** How far the collar is in each step. */
    private fun reaches(steps: Int): List<List<Reach>> =
        if (steps == 0) {
            listOf(emptyList())
        } else {
            reaches(steps - 1).flatMap { before -> Reach.entries.map { before + it } }
        }

    @TestFactory
    fun `each order ends with the intervals of the collar`(): List<DynamicTest> =
        orders.flatMap { order ->
            listOf(true, false).map { isTurnedOff ->
                val end = if (isTurnedOff) "turned off" else "over by itself"
                dynamicTest("${order.joinToString()}, with a search that is $end") {
                    for (reaches in reaches(order.size)) {
                        play(order, reaches, isTurnedOff, own = TrackerIntervals(60, 30))
                    }
                }
            }
        }

    @TestFactory
    fun `a collar that is faster than an outing is never made slower`(): List<DynamicTest> =
        orders.map { order ->
            dynamicTest(order.joinToString()) {
                play(order, order.map { Reach.BOTH }, isTurnedOff = true, own = TrackerIntervals(20, 10))
            }
        }

    private fun play(
        order: List<Step>,
        reaches: List<Reach>,
        isTurnedOff: Boolean,
        own: TrackerIntervals,
    ) = runTest {
        val collar = RealCollar(own)
        val phone = PhoneBench(this, collar)
        phone.setUp()
        val story = "$order with $reaches"
        var isOut = false
        var isSearched = false
        order.zip(reaches).forEach { (step, reach) ->
            phone.reach = reach
            when (step) {
                Step.OUTING_STARTS -> phone.startOuting().also { isOut = true }
                Step.OUTING_ENDS -> phone.endOuting().also { isOut = false }
                Step.SEARCH_STARTS -> phone.keeper.startSearch(collar.num).also { isSearched = true }
                Step.SEARCH_ENDS -> phone.endSearch(isTurnedOff).also { isSearched = false }
            }
            goOn(phone)
            val wanted =
                when {
                    isSearched -> IntervalProfile.SEARCH
                    isOut -> IntervalProfile.OUTING
                    else -> IntervalProfile.NORMAL
                }
            phone.check(collar, wanted, "$step of $story")
        }
        phone.reach = Reach.BOTH
        goOn(phone)
        phone.check(collar, IntervalProfile.NORMAL, "In the end of $story")
    }

    /** Long enough to try again, if the collar is heard. */
    private suspend fun TestScope.goOn(phone: PhoneBench) =
        repeat(2) {
            advanceTimeBy(61.seconds)
            phone.hear()
            runCurrent()
        }

    private suspend fun PhoneBench.check(
        collar: RealCollar,
        wanted: IntervalProfile,
        story: String,
    ) {
        val state = state()
        assertEquals(wanted, state?.profile ?: IntervalProfile.NORMAL, story)
        // Whatever the app believes is true.
        if (state == null || state.status == IntervalStatus.CONFIRMED) {
            assertEquals(state?.requested ?: collar.own, collar.intervals, "What the app says. $story")
        }
        if (reach == Reach.BOTH) {
            assertEquals(IntervalStatus.CONFIRMED, state?.status ?: IntervalStatus.CONFIRMED, story)
            assertEquals(wanted.intervals(collar.own), collar.intervals, story)
        }
    }

    private fun IntervalProfile.intervals(own: TrackerIntervals) =
        when (this) {
            IntervalProfile.NORMAL -> own
            IntervalProfile.OUTING -> listOf(own, TrackerIntervals(30, 15)).minBy { it.positionSec }
            IntervalProfile.SEARCH -> TrackerIntervals(15, 5)
        }
}
