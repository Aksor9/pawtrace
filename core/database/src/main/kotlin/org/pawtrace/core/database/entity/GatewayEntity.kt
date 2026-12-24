package org.pawtrace.core.database.entity

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum

/** How the phone reaches a gateway. The names are stored, so never rename one. */
internal enum class Transport { BLE, TCP, USB }

@Entity(tableName = "gateway")
internal data class GatewayEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val transport: Transport,
    val address: String,
    /** The port of TCP, or the speed of USB. */
    val number: Int?,
    val isDefault: Boolean,
    val nodeNum: Long?,
) {
    fun toModel() =
        Gateway(
            id = GatewayId(id),
            displayName = displayName,
            target =
                when (transport) {
                    Transport.BLE -> GatewayTarget.Ble(address)
                    Transport.TCP -> GatewayTarget.Tcp(address, checkNotNull(number))
                    Transport.USB -> GatewayTarget.Usb(address, checkNotNull(number))
                },
            isDefault = isDefault,
            nodeNum = nodeNum?.let(::NodeNum),
        )
}

/** Null for a simulated one. */
internal fun Gateway.toEntity(): GatewayEntity? =
    when (val to = target) {
        is GatewayTarget.Ble -> entity(Transport.BLE, to.address)
        is GatewayTarget.Tcp -> entity(Transport.TCP, to.host, to.port)
        is GatewayTarget.Usb -> entity(Transport.USB, to.deviceId, to.baudRate)
        is GatewayTarget.Simulated -> null
    }

private fun Gateway.entity(
    transport: Transport,
    address: String,
    number: Int? = null,
) = GatewayEntity(id.value, displayName, transport, address, number, isDefault, nodeNum?.value)
