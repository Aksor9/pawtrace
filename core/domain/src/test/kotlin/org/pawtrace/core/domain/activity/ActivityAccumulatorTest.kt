package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.activity.Trails.RULES
import org.pawtrace.core.domain.activity.Trails.START
import org.pawtrace.core.domain.activity.Trails.at
import org.pawtrace.core.domain.activity.Trails.pathOf
import org.pawtrace.core.domain.settings.AppSettings
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The live statistics are those that the outing has when it ends. */
class ActivityAccumulatorTest {
    private val end = START + 12.hours

    @Test
    fun `it gives the same as computing everything at once, after each position`() {
        repeat(300) { seed ->
            val random = Random(seed)
            val animal = Trails.random(random)
            // Most of them arrive in order, but another node can repeat an old one.
            val arrival = animal.toMutableList()
            repeat(random.nextInt(4)) {
                val late = arrival.removeAt(random.nextInt(arrival.size))
                arrival.add(random.nextInt(arrival.size + 1), late)
            }
            val steps = Trails.random(random)
            val user = UserPath(ActivityRules.ofUser(AppSettings.DEFAULT))
            val live = ActivityAccumulator(RULES, user, START)
            val walked = ArrayDeque(steps)
            arrival.forEachIndexed { index, point ->
                while (walked.isNotEmpty() && (walked.first().time <= point.time || random.nextBoolean())) {
                    user.add(walked.removeFirst())
                }
                live.add(point)
                val known = pathOf(steps.take(steps.size - walked.size))
                val all = ActivityStats.of(arrival.take(index + 1), known, RULES, START..end)
                assertEquals(all, live.stats(end), "Seed $seed, position $index")
            }
        }
    }

    @Test
    fun `what was before the outing does not count`() {
        val live = ActivityAccumulator(RULES, user = null, from = START + 1.minutes)
        listOf(at(0.minutes), at(1.minutes, 100.0), at(2.minutes, 200.0)).forEach(live::add)
        assertEquals(2, live.stats(end).quality.fixes)
        assertEquals(1.minutes, live.stats(end).duration)
    }
}
