package org.pawtrace.core.domain.hardware

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.testing.contract.HardwareRegistryContract
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class JsonHardwareRegistryTest {
    private val bundled = JsonHardwareRegistry()

    private suspend fun HardwareRegistry.read(hwModel: String) =
        assertIs<AppResult.Ok<HardwareCapabilities>>(capabilitiesOf(hwModel)).value

    @TestFactory
    fun contract(): List<DynamicTest> =
        HardwareRegistryContract.cases { JsonHardwareRegistry() }.map { dynamicTest(it.name) { it.run() } }

    /** This model exists only as a file in the resources of the tests. */
    @Test
    fun `a new model needs only a file`() =
        runTest {
            val expected =
                HardwareCapabilities(
                    hwModel = "TEST_MODEL",
                    verified = true,
                    hasBuzzer = false,
                    listensBetweenBroadcasts = true,
                    positionFlags = setOf(PositionFlag.ALTITUDE),
                    bluetoothModes = setOf(BluetoothMode.RANDOM_PIN),
                )
            assertEquals(expected, bundled.read("TEST_MODEL"))
        }

    @Test
    fun `the T1000-E is known but not verified yet`() =
        runTest {
            val tracker = bundled.read("TRACKER_T1000_E")
            assertEquals("SenseCAP T1000-E", tracker.productName)
            assertTrue(tracker.hasBuzzer)
            assertEquals(700, tracker.battery?.capacityMah)
            assertEquals(180, tracker.minPositionReplySec)
            // The hardware spike (S0-T09) has to confirm these two with a real one.
            assertFalse(tracker.verified)
            assertFalse(tracker.listensBetweenBroadcasts)
        }

    @TestFactory
    fun `every bundled file is valid`(): List<DynamicTest> {
        val directory = File(checkNotNull(javaClass.getResource("/hardware/TRACKER_T1000_E.json")).toURI()).parentFile
        val models = checkNotNull(directory.listFiles()).map { it.nameWithoutExtension }
        return models.map { model ->
            dynamicTest(model) { runTest { assertEquals(model, bundled.read(model).hwModel) } }
        }
    }

    @TestFactory
    fun `an invalid file is rejected with its field`(): List<DynamicTest> {
        val valid = checkNotNull(javaClass.getResource("/hardware/TRACKER_T1000_E.json")).readText()
        return listOf(
            Triple("hasBuzzer", """"hasBuzzer": true,""", ""),
            Triple("hasBuzzer", """"hasBuzzer": true""", """"hasBuzzer": "yes""""),
            Triple("hasBuzer", "hasBuzzer", "hasBuzer"),
            Triple("schemaVersion", """"schemaVersion": 1""", """"schemaVersion": 2"""),
            Triple("hwModel", """"TRACKER_T1000_E"""", """"RAK4631""""),
            Triple(
                "bluetoothModes",
                Regex(""""bluetoothModes": \[[^]]*]""").find(valid)!!.value,
                """"bluetoothModes": []""",
            ),
            Triple("minPositionReplySec", """"minPositionReplySec": 180""", """"minPositionReplySec": 0"""),
            Triple("battery.capacityMah", "700", "0"),
            Triple("battery.curve", """"percent": 100""", """"percent": 99"""),
            Triple("battery.curve", "4042", "4190"),
        ).map { (field, old, new) ->
            dynamicTest("$field: $new") {
                assertTrue(old in valid)
                val registry = JsonHardwareRegistry(read = { valid.replace(old, new) })
                runTest {
                    assertEquals(
                        AppResult.Err(AppError.InvalidInput(field)),
                        registry.capabilitiesOf("TRACKER_T1000_E"),
                    )
                }
            }
        }
    }
}
