package org.pawtrace.app.world

import org.junit.Test
import org.pawtrace.core.meshsimulator.ScenarioReader
import org.pawtrace.feature.settings.entry.DemoScenarios
import kotlin.test.assertEquals

class DemoScenariosTest {
    @Test
    fun `the settings offer what the simulator can play`() =
        assertEquals(ScenarioReader.BUNDLED.toSet(), DemoScenarios.keys)
}
