package org.pawtrace.core.domain.protocol

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.protocol.ProtocolLimits.Defaults as Limits

/** Checks a profile that the user edited or imported. */
public object ProtocolProfileValidator {
    private val uuid = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)

    /** Bluetooth always asks for six digits. */
    private val pin = Regex("""\d{6}""")
    private val version = Regex("""\d+\.\d+\.\d+""")

    /** The same profile, or [AppError.InvalidInput] with the name of the first wrong field. */
    public fun validate(profile: ProtocolProfile): AppResult<ProtocolProfile> {
        val wrong = checks(profile).firstOrNull { (_, valid) -> !valid }
        return if (wrong == null) AppResult.Ok(profile) else AppResult.Err(AppError.InvalidInput(wrong.first))
    }

    private fun checks(profile: ProtocolProfile): List<Pair<String, Boolean>> =
        with(profile) {
            listOf(
                "schemaVersion" to (schemaVersion == 1),
                "bleServiceUuid" to uuid.matches(bleServiceUuid),
                "bleToRadioUuid" to uuid.matches(bleToRadioUuid),
                "bleFromRadioUuid" to uuid.matches(bleFromRadioUuid),
                "bleFromNumUuid" to uuid.matches(bleFromNumUuid),
                "bleMtu" to (bleMtu in Limits.MTU),
                "gattTimeoutSec" to (gattTimeoutSec in Limits.TIMEOUT_SEC),
                "frameStart" to (frameStart.size == Limits.FRAME_START_BYTES && frameStart.all(Limits.BYTE::contains)),
                "maxFrameBytes" to (maxFrameBytes in Limits.FRAME_BYTES),
                "tcpPort" to (tcpPort in Limits.PORT),
                "serialBaudRate" to (serialBaudRate in Limits.BAUD_RATE),
                "serialHeartbeatSec" to (serialHeartbeatSec in Limits.TIMEOUT_SEC),
                "handshakeInactivitySec" to (handshakeInactivitySec in Limits.HANDSHAKE_SEC),
                "handshakeMaxSec" to
                    (handshakeMaxSec in Limits.HANDSHAKE_SEC && handshakeMaxSec >= handshakeInactivitySec),
                "restartWithinSec" to (restartWithinSec in Limits.TIMEOUT_SEC),
                "minFirmware" to version.matches(minFirmware),
                "lastTestedFirmware" to version.matches(lastTestedFirmware),
                "degreesPerUnit" to (degreesPerUnit > 0.0 && degreesPerUnit <= 1.0),
                "channelKeyBytes" to (channelKeyBytes in Limits.CHANNEL_KEY_BYTES),
                "channelNameMaxBytes" to (channelNameMaxBytes in Limits.NAME_BYTES),
                "nodeNameMaxBytes" to (nodeNameMaxBytes in Limits.NAME_BYTES),
                "nodeShortNameMaxBytes" to (nodeShortNameMaxBytes in Limits.NAME_BYTES),
                "maxAdminKeys" to (maxAdminKeys in Limits.ADMIN_KEYS),
                "factoryPin" to pin.matches(factoryPin),
                "regions" to (regions.isNotEmpty() && regions.keys.all { it.isNotBlank() }),
                "broadcastAddress" to (broadcastAddress in Limits.ADDRESS),
                "preambleSymbols" to (preambleSymbols in Limits.PREAMBLE_SYMBOLS),
                "positionPacket" to
                    (positionPacket.bytes in Limits.PACKET_BYTES && positionPacket.flagBytes.values.all { it >= 0 }),
            )
        }
}
