package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.DeviceMetrics
import org.meshtastic.proto.HardwareModel
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.User
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey

/** Nodes are numbers of 32 bits without a sign. Zero and the broadcast address are not nodes. */
internal fun nodeNumOrNull(number: Int): NodeNum? =
    number.toUInt().takeIf { it != 0u && it != UInt.MAX_VALUE }?.let { NodeNum(it.toLong()) }

/** This node with what [user] says about it. */
internal fun Node.with(user: User?): Node =
    if (user == null) {
        this
    } else {
        copy(
            longName = user.long_name.ifBlank { null },
            shortName = user.short_name.ifBlank { null },
            hwModel = user.hw_model.nameOrNull(),
            role = user.role.name,
            publicKey = user.public_key.takeIf { it.size > 0 }?.let { PublicKey(it.base64()) },
        )
    }

/** `null` until the node has a key. */
internal fun NodeInfo.contact(): NodeContact? {
    val number = nodeNumOrNull(num)
    val key = user?.public_key?.takeIf { it.size > 0 }
    return if (number == null || key == null) null else NodeContact(number, user.name(), PublicKey(key.base64()))
}

internal fun User?.name() = NodeName(this?.long_name.orEmpty(), this?.short_name.orEmpty())

/** A node that is plugged in says more than 100. */
internal val DeviceMetrics.batteryPct: Int?
    get() = battery_level?.takeIf { it >= 0 }?.coerceAtMost(FULL)

internal fun HardwareModel.nameOrNull(): String? = name.takeIf { this != HardwareModel.UNSET }

private const val FULL = 100
