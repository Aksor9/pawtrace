package org.pawtrace.core.domain.activity

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.outing.OutingBench
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.testing.contract.Samples
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** RF-EST-05, and what stays of it when the outing ends. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveActivityTest {
    private val bench = OutingBench()

    @Test
    fun `it changes with each position of the outing in progress`() =
        runTest {
            bench.setUp()
            with(bench) {
                var now: OutingActivity? = null
                backgroundScope.launch { live.activity.collect { now = it } }
                runCurrent()
                assertNull(now)

                outings.start(outing)
                runCurrent()
                assertEquals(setOf(nala.id, luna.id), now?.animals?.keys)
                assertEquals(ActivityStats(), now?.user)

                val distances =
                    listOf(0.0, 80.0, 160.0).map {
                        hear(nala, it)
                        walk(toEastM = 0.0)
                        clock.advanceBy(1.minutes)
                        runCurrent()
                        assertNotNull(now?.animals?.get(nala.id)).distanceM
                    }
                val expected = listOf(0.0, 80.0, 160.0)
                expected.zip(distances).forEach { (distanceM, actual) -> assertEquals(distanceM, actual, 0.5) }
                assertEquals(160.0, assertNotNull(now?.animals?.get(nala.id)?.farthestM), 0.5)
                assertEquals(
                    0,
                    now
                        ?.animals
                        ?.get(luna.id)
                        ?.quality
                        ?.fixes,
                )

                outings.finish(outing.id, clock.now())
                runCurrent()
                assertNull(now)
            }
        }

    @Test
    fun `a change of the settings or of who counts starts again with what there is`() =
        runTest {
            bench.setUp()
            with(bench) {
                outings.start(outing)
                listOf(0.0, 12.0, 24.0).forEach {
                    hear(nala, it)
                    clock.advanceBy(1.minutes)
                }

                suspend fun distanceM() =
                    assertNotNull(
                        live.activity
                            .first()
                            ?.animals
                            ?.get(nala.id),
                    ).distanceM
                assertEquals(24.0, distanceM(), 0.5)
                settings.set(Defaults.STATS_STATIONARY_JITTER_M, 50)
                assertEquals(0.0, distanceM())
                outings.edit(outing.copy(cut = OutingCut(subjects = setOf(nala.id))))
                assertEquals(
                    setOf(luna.id),
                    live.activity
                        .first()
                        ?.animals
                        ?.keys,
                )
            }
        }

    /** RF-EST-01: what the user sees at the end is what is stored. */
    @Test
    fun `when the outing ends, the numbers stay the same`() =
        runTest {
            bench.setUp()
            with(bench) {
                outings.start(outing)
                terrain.heightM = { 1_500 + (it.lonE7 % 90_000) / 1_000.0 }
                val random = Random(5)
                var last: OutingActivity? = null
                val watch = backgroundScope.launch { live.activity.collect { last = it ?: last } }
                var place = 0.0
                repeat(200) {
                    place += random.nextDouble(-20.0, 40.0)
                    hear(nala, place)
                    if (random.nextBoolean()) hear(luna, place / 2)
                    walk(toEastM = place / 3)
                    runCurrent()
                    clock.advanceBy(random.nextInt(10, 40).seconds)
                }
                runCurrent()
                watch.cancel()
                val end = clock.now()
                outings.finish(outing.id, end)
                backgroundScope.launch { computer.run() }
                runCurrent()
                val stored = assertNotNull(activities.ofOuting(outing.id).first())
                // With the relief, because the GPS of the bench always says the same altitude.
                assertTrue(assertNotNull(stored.animals.getValue(nala.id).climb).gainM > 0)

                // Only the end of the outing moved a little.
                fun OutingActivity.withoutCoverage() =
                    (animals.values + user).map { it.copy(quality = it.quality.copy(coveragePct = 0)) }
                assertEquals(last?.withoutCoverage(), stored.withoutCoverage())
            }
        }

    @Test
    fun `cutting an outing computes it again, and its positions stay`() =
        runTest {
            bench.setUp()
            with(bench) {
                outings.start(outing)
                (0..10).forEach {
                    hear(nala, it * 80.0)
                    clock.advanceBy(1.minutes)
                }
                outings.finish(outing.id, clock.now())
                backgroundScope.launch { computer.run() }
                runCurrent()

                suspend fun distanceM() =
                    activities
                        .ofOuting(outing.id)
                        .first()
                        ?.animals
                        ?.get(nala.id)
                        ?.distanceM
                assertEquals(800.0, assertNotNull(distanceM()), 1.0)
                val cut = OutingCut(Samples.START + 2.minutes, Samples.START + 7.minutes)
                outings.edit(outing.copy(cut = cut))
                runCurrent()
                assertEquals(400.0, assertNotNull(distanceM()), 1.0)
                outings.edit(outing.copy(cut = cut.copy(subjects = setOf(nala.id))))
                runCurrent()
                assertNull(distanceM())
                outings.edit(outing)
                runCurrent()
                assertEquals(800.0, assertNotNull(distanceM()), 1.0)
                assertEquals(11, positions.ofOuting(outing.id).first().size)
            }
        }
}
