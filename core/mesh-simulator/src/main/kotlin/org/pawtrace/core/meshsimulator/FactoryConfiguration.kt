package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.FrequencySlot
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioPreset

/** How a node comes from the shop. The firmware sets these values the first time that it starts. */
internal val FactoryConfiguration =
    NodeConfiguration(
        radioPreset = RadioPreset.LONG_FAST,
        frequencySlot = FrequencySlot.BY_CHANNEL_NAME,
        // A key of one byte is the one that everyone knows.
        mainChannel = NodeChannel("LongFast", Secret(byteArrayOf(1)), isPublic = true, positionPrecisionBits = 13),
        positionInOtherChannels = false,
        administrators = emptySet(),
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

/** For the scenarios where somebody has already set up the nodes. */
internal val PrivateChannel =
    NodeChannel("Simulation", Secret(ByteArray(32)), isPublic = false, positionPrecisionBits = 32)
