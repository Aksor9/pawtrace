package org.pawtrace.core.domain.protocol

import kotlinx.serialization.Serializable
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.json.StrictJson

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
    public val minFirmware: String,
    /** The last one that passed the tests of the app. A newer one works too, but the app says it. */
    public val lastTestedFirmware: String,
    public val degreesPerUnit: Double,
    public val broadcastAddress: Long,
) {
    public fun toJson(): String = StrictJson.encode(serializer(), this)

    public companion object {
        /** Reads and validates a profile. The error names the field that is wrong. */
        public fun fromJson(text: String): AppResult<ProtocolProfile> =
            StrictJson.decode(serializer(), text).flatMap(ProtocolProfileValidator::validate)
    }
}
