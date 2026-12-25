package org.pawtrace.core.domain.hardware

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.json.StrictJson

/**
 * Reads the capabilities of each model from `<hwModel>.json`. Supporting another model takes a file
 * and no code.
 *
 * @param read content of a file of the registry, or `null` if it does not exist.
 */
public class JsonHardwareRegistry(
    private val read: (fileName: String) -> String? = ::readBundled,
) : HardwareRegistry {
    override suspend fun capabilitiesOf(hwModel: String?): AppResult<HardwareCapabilities> {
        // The name comes from the mesh: anything that is not a plain name could escape the directory.
        val text = hwModel?.takeIf(MODEL_NAME::matches)?.let { read("$it.json") }
        return if (text == null) AppResult.Ok(HardwareCapabilities.CONSERVATIVE) else parse(hwModel, text)
    }

    private fun parse(
        hwModel: String,
        text: String,
    ): AppResult<HardwareCapabilities> =
        StrictJson.decode(HardwareCapabilities.serializer(), text).flatMap { capabilities ->
            val wrong = checks(hwModel, capabilities).firstOrNull { (_, valid) -> !valid }
            if (wrong == null) AppResult.Ok(capabilities) else AppResult.Err(AppError.InvalidInput(wrong.first))
        }

    private fun checks(
        hwModel: String,
        capabilities: HardwareCapabilities,
    ): List<Pair<String, Boolean>> {
        val battery = capabilities.battery
        return listOf(
            "schemaVersion" to (capabilities.schemaVersion == HardwareCapabilities.SCHEMA_VERSION),
            "hwModel" to (capabilities.hwModel == hwModel),
            "bluetoothModes" to capabilities.bluetoothModes.isNotEmpty(),
            "minPositionReplySec" to (capabilities.minPositionReplySec?.let { it > 0 } ?: true),
            "battery.capacityMah" to (battery == null || battery.capacityMah > 0),
            "battery.curve" to (battery == null || battery.curve.isDischarge()),
            "battery.currents" to listOfNotNull(battery?.transmitMa, battery?.gpsMa).all { it >= 0 },
        )
    }

    /** From full to empty, with no repeated voltage. */
    private fun List<ChargePoint>.isDischarge(): Boolean =
        firstOrNull()?.percent == Defaults.FULL_PERCENT &&
            last().percent == 0 &&
            zipWithNext().all { (a, b) -> a.millivolts > b.millivolts && a.percent > b.percent }

    private object Defaults {
        const val FULL_PERCENT = 100
    }

    private companion object {
        val MODEL_NAME = Regex("[A-Z0-9_]+")

        fun readBundled(fileName: String): String? =
            JsonHardwareRegistry::class.java
                .getResourceAsStream("/hardware/$fileName")
                ?.use { it.readBytes().decodeToString() }
    }
}
