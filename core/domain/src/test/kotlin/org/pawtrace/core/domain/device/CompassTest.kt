package org.pawtrace.core.domain.device

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.model.Heading
import kotlin.test.assertEquals

class CompassTest {
    private suspend fun statesOf(all: Flow<Heading>): List<Compass> =
        object : HeadingSource {
            override val headings = all
        }.compass.toList()

    @Test
    fun `it stops at the last heading that was reliable`() =
        runTest {
            val headings =
                listOf(
                    Heading(10.0, needsCalibration = true),
                    Heading(20.0),
                    Heading(150.0, needsCalibration = true),
                    Heading(200.0, needsCalibration = true),
                    Heading(30.0),
                )
            assertEquals(
                listOf(
                    Compass.Starting,
                    Compass.Frozen(last = null),
                    Compass.Steady(Heading(20.0)),
                    Compass.Frozen(Heading(20.0)),
                    Compass.Frozen(Heading(20.0)),
                    Compass.Steady(Heading(30.0)),
                ),
                statesOf(flowOf(*headings.toTypedArray())),
            )
        }

    @Test
    fun `a phone without a compass is not waited for`() =
        runTest { assertEquals(listOf(Compass.Starting, Compass.Missing), statesOf(emptyFlow())) }
}
