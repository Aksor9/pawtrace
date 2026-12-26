package org.pawtrace.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Writes the list of what the app uses from its start: see `docs/testing/performance.md`. */
@RunWith(AndroidJUnit4::class)
class BaselineProfile {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() =
        rule.collect(Journey.PACKAGE, MAX_ITERATIONS) {
            val journey = Journey(this)
            journey.startDemo()
            journey.lookAround()
        }

    private companion object {
        /** The animals of the demo never do exactly the same, so the list of what the app uses never settles. */
        const val MAX_ITERATIONS = 5
    }
}
