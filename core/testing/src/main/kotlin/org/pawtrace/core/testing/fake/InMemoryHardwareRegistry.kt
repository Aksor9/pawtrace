package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.hardware.HardwareRegistry

public class InMemoryHardwareRegistry(
    private vararg val models: HardwareCapabilities,
) : HardwareRegistry {
    override suspend fun capabilitiesOf(hwModel: String?): AppResult<HardwareCapabilities> =
        AppResult.Ok(models.find { it.hwModel == hwModel } ?: HardwareCapabilities.CONSERVATIVE)
}
