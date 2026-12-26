package org.pawtrace.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The figures of RNF-PERF-01, 03 and 05, which only mean something on a real phone: see
 * `docs/testing/performance.md`.
 */
@RunWith(AndroidJUnit4::class)
class Benchmarks {
    @get:Rule
    val rule = MacrobenchmarkRule()

    /** As the app comes from the shop. */
    private val installed = CompilationMode.Partial(BaselineProfileMode.Require)

    /** `timeToFullDisplay` is the one of the map. */
    @Test
    fun startWithTheProfile() = start(installed)

    /** To know what the profile is worth. */
    @Test
    fun startWithoutTheProfile() = start(CompilationMode.None())

    private fun start(compilation: CompilationMode) =
        rule.measureRepeated(
            packageName = Journey.PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            iterations = ITERATIONS,
            compilationMode = compilation,
            startupMode = StartupMode.COLD,
            setupBlock = { if (iteration == 0) Journey(this).startDemo() },
        ) { Journey(this).open() }

    @OptIn(ExperimentalMetricApi::class)
    @Test
    fun moveTheMap() =
        rule.measureRepeated(
            packageName = Journey.PACKAGE,
            metrics = listOf(FrameTimingMetric(), MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
            iterations = ITERATIONS,
            compilationMode = installed,
            setupBlock = { Journey(this).startDemo() },
        ) { repeat(MOVES) { Journey(this).moveMap() } }

    private companion object {
        const val ITERATIONS = 10
        const val MOVES = 5
    }
}
