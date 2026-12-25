package org.pawtrace.core.domain.interval

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.settings.Defaults
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/**
 * Two people of a group make the same collar faster, each one with their own phone and gateway, in every possible
 * order and although an order or its answer is lost. In the end it has its own intervals (REV-11, RF-EXP-05).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TwoPhonesTest {
    private enum class Person { MARTA, LUIS }

    /** @param isOn whether they make the collar faster, or they do not need it any more. */
    private data class Step(
        val person: Person,
        val isOn: Boolean,
    ) {
        override fun toString() = "$person ${if (isOn) "on" else "off"}"
    }

    private enum class Way { OUTING, SEARCH }

    private val own = TrackerIntervals(60, 30)

    private val orders: List<List<Step>> =
        Person.entries.let { (marta, luis) ->
            listOf(marta to luis, luis to marta).flatMap { (one, other) ->
                listOf(
                    listOf(Step(one, true), Step(one, false), Step(other, true), Step(other, false)),
                    listOf(Step(one, true), Step(other, true), Step(one, false), Step(other, false)),
                    listOf(Step(one, true), Step(other, true), Step(other, false), Step(one, false)),
                )
            }
        }

    private val reaches: List<List<Reach>> =
        Reach.entries.flatMap { first ->
            Reach.entries.flatMap { second ->
                Reach.entries.flatMap { third -> Reach.entries.map { listOf(first, second, third, it) } }
            }
        }

    @TestFactory
    fun `with what whoever set it up said, the collar ends with its own intervals`(): List<DynamicTest> =
        orders.flatMap { order ->
            Way.entries.flatMap { marta ->
                Way.entries.map { luis ->
                    dynamicTest("$order, Marta with $marta and Luis with $luis") {
                        reaches.forEach { play(order, it, mapOf(Person.MARTA to marta, Person.LUIS to luis), own) }
                    }
                }
            }
        }

    @TestFactory
    fun `with the same settings, nobody has to say it`(): List<DynamicTest> =
        orders.flatMap { order ->
            Way.entries.map { way ->
                dynamicTest("$order with $way") {
                    reaches.forEach { play(order, it, Person.entries.associateWith { way }, agreed = null) }
                }
            }
        }

    private fun play(
        order: List<Step>,
        reaches: List<Reach>,
        ways: Map<Person, Way>,
        agreed: TrackerIntervals?,
    ) = runTest {
        val collar = RealCollar(own)
        val phones = Person.entries.associateWith { PhoneBench(this, collar) }
        phones.values.forEach { it.setUp(agreed) }
        order.zip(reaches).forEach { (step, reach) ->
            val phone = phones.getValue(step.person)
            phone.reach = reach
            phone.make(ways.getValue(step.person), step.isOn, collar)
            goOn(collar, phones.values, 2)
        }
        phones.values.forEach { it.reach = Reach.BOTH }
        goOn(collar, phones.values, 3)
        assertEquals(own, collar.intervals, "$order with $reaches")
        phones.values.forEach { phone ->
            assertEquals(IntervalStatus.CONFIRMED, phone.state()?.status ?: IntervalStatus.CONFIRMED)
        }
    }

    private suspend fun PhoneBench.make(
        way: Way,
        isOn: Boolean,
        collar: RealCollar,
    ) {
        when (way) {
            Way.OUTING -> if (isOn) startOuting() else endOuting()
            Way.SEARCH -> if (isOn) keeper.startSearch(collar.num) else endSearch()
        }
    }

    /** The collar says where it is at its own pace. */
    private suspend fun TestScope.goOn(
        collar: RealCollar,
        phones: Collection<PhoneBench>,
        positions: Int,
    ) = repeat(positions) {
        advanceTimeBy(maxOf(collar.intervals.positionSec, 31).seconds)
        phones.forEach { it.locate() }
        runCurrent()
    }

    @Test
    fun `who still searches gets the fast collar again, although the other one has given it back`() =
        runTest {
            val collar = RealCollar(own)
            val (marta, luis) = List(2) { PhoneBench(this, collar).also { it.setUp(own) } }
            val both = listOf(marta, luis)
            both.forEach { it.keeper.startSearch(collar.num) }
            goOn(collar, both, 2)
            val fast = TrackerIntervals(15, 5)
            assertEquals(fast, collar.intervals)

            marta.keeper.stopSearch(collar.num)
            goOn(collar, both, 1)
            assertEquals(own, collar.intervals)
            // Until there are enough positions, a slow collar looks like one whose packets are lost.
            repeat(12) {
                advanceTimeBy(collar.intervals.positionSec.seconds)
                both.forEach { it.locate() }
                runCurrent()
            }
            assertEquals(fast, collar.intervals)
            assertEquals(IntervalProfile.NORMAL, marta.state()?.profile)
            luis.keeper.stopSearch(collar.num)
            goOn(collar, both, 2)
            assertEquals(own, collar.intervals)
        }

    @Test
    fun `nobody makes slower what another one has made faster`() =
        runTest {
            val collar = RealCollar(own)
            val (marta, luis) = List(2) { PhoneBench(this, collar).also { it.setUp(own) } }
            luis.settings.set(Defaults.CMD_SEARCH_MODE_INTERVAL_SEC, 10)
            luis.keeper.startSearch(collar.num)
            goOn(collar, listOf(marta, luis), 2)
            val fastest = collar.intervals
            assertEquals(10, fastest.positionSec)
            marta.keeper.startSearch(collar.num)
            goOn(collar, listOf(marta, luis), 2)
            assertEquals(fastest, collar.intervals)
            assertEquals(IntervalStatus.CONFIRMED, marta.state()?.status)
            marta.keeper.stopSearch(collar.num)
            goOn(collar, listOf(marta, luis), 2)
            assertEquals(fastest, collar.intervals)
        }
}
