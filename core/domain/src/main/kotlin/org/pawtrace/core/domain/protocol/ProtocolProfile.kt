package org.pawtrace.core.domain.protocol

import kotlinx.serialization.Serializable
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.json.StrictJson
import org.pawtrace.core.model.PositionFlag

/**
 * The constants of the Meshtastic protocol (SDD §9.6). They are data so that a derived firmware or a
 * future version can be used without publishing the app again. Only [DefaultProtocolProfile] has values.
 */
@Serializable
public data class ProtocolProfile(
    public val schemaVersion: Int,
    public val bleServiceUuid: String,
    public val bleToRadioUuid: String,
    public val bleFromRadioUuid: String,
    public val bleFromNumUuid: String,
    public val bleMtu: Int,
    public val gattTimeoutSec: Int,
    /** Bytes that start each frame over TCP and serial, as unsigned values. */
    public val frameStart: List<Int>,
    public val maxFrameBytes: Int,
    public val tcpPort: Int,
    public val serialBaudRate: Int,
    public val serialHeartbeatSec: Int,
    /** The handshake fails after this time without data (REV-07). */
    public val handshakeInactivitySec: Int,
    /** The handshake fails after this time in total, even if data keeps arriving (REV-07). */
    public val handshakeMaxSec: Int,
    /** A node that saves its configuration restarts before this time. */
    public val restartWithinSec: Int,
    public val minFirmware: String,
    /** The last one that passed the tests of the app. A newer one works too, but the app says it. */
    public val lastTestedFirmware: String,
    public val degreesPerUnit: Double,
    /** Of those that the app makes. The nodes also accept shorter ones. */
    public val channelKeyBytes: Int,
    public val channelNameMaxBytes: Int,
    public val nodeNameMaxBytes: Int,
    public val nodeShortNameMaxBytes: Int,
    /** How many nodes can give orders to another one. */
    public val maxAdminKeys: Int,
    /** What every new node without a screen asks for before it pairs with a phone. */
    public val factoryPin: String,
    /**
     * Those that the app offers for a node without one, with the ISO codes of their countries. Those that
     * need their own presets are not here.
     */
    public val regions: Map<String, List<String>>,
    public val broadcastAddress: Long,
    /** What a node sends before each packet, so that the rest get ready. */
    public val preambleSymbols: Int,
    public val positionPacket: PositionPacket,
) {
    public fun toJson(): String = StrictJson.encode(serializer(), this)

    public companion object {
        /** Reads and validates a profile. The error names the field that is wrong. */
        public fun fromJson(text: String): AppResult<ProtocolProfile> =
            StrictJson.decode(serializer(), text).flatMap(ProtocolProfileValidator::validate)
    }
}

/** How long the packets with a position are. It is a little different each time, because small numbers are shorter. */
@Serializable
public data class PositionPacket(
    /** Of one with only the place, its time and its precision, with the header of Meshtastic. */
    public val bytes: Int,
    /** What each other thing adds. Those that are not here change what others carry, and not how long it is. */
    public val flagBytes: Map<PositionFlag, Int>,
) {
    public fun bytesWith(flags: Set<PositionFlag>): Int = bytes + flags.sumOf { flagBytes[it] ?: 0 }
}
