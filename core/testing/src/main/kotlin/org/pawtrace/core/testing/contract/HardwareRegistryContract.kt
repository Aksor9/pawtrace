package org.pawtrace.core.testing.contract

import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.hardware.HardwareRegistry
import kotlin.test.assertEquals

/** The implementation must know the model `TRACKER_T1000_E`. */
public val HardwareRegistryContract: PortContract<HardwareRegistry> =
    PortContract {
        case("a known model has its own capabilities") { registry ->
            assertEquals("TRACKER_T1000_E", registry.capabilitiesOf("TRACKER_T1000_E").assertOk().hwModel)
        }
        case("an unknown model promises nothing") { registry ->
            listOf(null, "", "NOT_A_MODEL", "../TRACKER_T1000_E", "UNSET").forEach {
                assertEquals(HardwareCapabilities.CONSERVATIVE, registry.capabilitiesOf(it).assertOk())
            }
        }
    }
