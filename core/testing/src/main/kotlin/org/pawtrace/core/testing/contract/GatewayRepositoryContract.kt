package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import kotlin.test.assertEquals

private val pocket = Gateway(GatewayId("1"), "Pocket", GatewayTarget.Ble("24:6F:28:AA:BB:CC"), nodeNum = Samples.NODE)
private val house = Gateway(GatewayId("2"), "House", GatewayTarget.Tcp("192.168.1.20", 4403))
private val cable = Gateway(GatewayId("3"), "Cable", GatewayTarget.Usb("1-1", 115_200))

public val GatewayRepositoryContract: PortContract<GatewayRepository> =
    PortContract {
        case("the first gateway is the default") { repository ->
            repository.save(pocket).assertOk()
            repository.save(house).assertOk()
            repository.save(cable).assertOk()
            assertEquals(listOf(cable, house, pocket.copy(isDefault = true)), repository.gateways.first())
        }
        case("there is only one default") { repository ->
            repository.save(pocket).assertOk()
            repository.save(house.copy(isDefault = true)).assertOk()
            assertEquals(listOf(house.copy(isDefault = true), pocket), repository.gateways.first())
            repository.save(house.copy(displayName = "Home")).assertOk()
            assertEquals(1, repository.gateways.first().count { it.isDefault })
        }
        case("a gateway can change") { repository ->
            repository.save(pocket).assertOk()
            val renamed = pocket.copy(displayName = "Backpack", isDefault = true)
            repository.save(renamed).assertOk()
            assertEquals(listOf(renamed), repository.gateways.first())
        }
        case("forgetting the default chooses another one") { repository ->
            repository.save(pocket).assertOk()
            repository.save(house).assertOk()
            repository.save(cable).assertOk()
            repository.forget(house.id).assertOk()
            assertEquals(listOf(cable, pocket.copy(isDefault = true)), repository.gateways.first())
            repository.forget(pocket.id).assertOk()
            assertEquals(listOf(cable.copy(isDefault = true)), repository.gateways.first())
            repository.forget(cable.id).assertOk()
            repository.forget(cable.id).assertNotFound()
            assertEquals(emptyList(), repository.gateways.first())
        }
        case("a simulation is not saved") { repository ->
            val demo = Gateway(GatewayId("4"), "Demo", GatewayTarget.Simulated("walk"))
            repository.save(demo).assertFails(AppError.InvalidInput("target"))
            assertEquals(emptyList(), repository.gateways.first())
        }
    }
