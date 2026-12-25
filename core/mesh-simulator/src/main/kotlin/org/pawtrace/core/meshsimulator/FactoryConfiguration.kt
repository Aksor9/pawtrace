package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag

/** How a node comes from the shop. The firmware sets these values the first time that it starts. */
internal val FactoryConfiguration =
    NodeConfiguration(
        role = NodeRole.CLIENT,
        positionBroadcastSec = 15 * 60,
        gpsUpdateSec = 2 * 60,
        smartBroadcast = true,
        positionFlags =
            setOf(
                PositionFlag.ALTITUDE,
                PositionFlag.ALTITUDE_MSL,
                PositionFlag.SPEED,
                PositionFlag.HEADING,
                PositionFlag.DOP,
                PositionFlag.SATINVIEW,
            ),
        deviceTelemetrySec = 30 * 60,
        externalNotificationBell = false,
    )
