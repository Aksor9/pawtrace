package org.pawtrace.core.domain.protocol

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.PositionFlag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ProtocolProfileTest {
    private val default = DefaultProtocolProfile.value

    /** SDD §9.6, with the handshake timeouts of REV-07. */
    @Test
    fun `the default profile has the values of the SDD`() {
        val expected =
            ProtocolProfile(
                schemaVersion = 1,
                bleServiceUuid = "6ba1b218-15a8-461f-9fa8-5dcae273eafd",
                bleToRadioUuid = "f75c76d2-129e-4dad-a1dd-7866124401e7",
                bleFromRadioUuid = "2c55e69e-4993-11ed-b878-0242ac120002",
                bleFromNumUuid = "ed9da18c-a800-4f66-a670-aa7547e34453",
                bleMtu = 512,
                gattTimeoutSec = 10,
                frameStart = listOf(0x94, 0xC3),
                maxFrameBytes = 512,
                tcpPort = 4403,
                serialBaudRate = 115_200,
                serialHeartbeatSec = 60,
                handshakeInactivitySec = 15,
                handshakeMaxSec = 180,
                restartWithinSec = 15,
                minFirmware = "2.5.0",
                lastTestedFirmware = "2.8.4",
                degreesPerUnit = 1e-7,
                channelKeyBytes = 32,
                channelNameMaxBytes = 11,
                nodeNameMaxBytes = 39,
                nodeShortNameMaxBytes = 4,
                maxAdminKeys = 3,
                factoryPin = "123456",
                // The one of the bridge between the app and the SDK looks at each of them.
                regions = default.regions,
                broadcastAddress = 0xFFFF_FFFF,
                preambleSymbols = 16,
                positionPacket =
                    PositionPacket(
                        bytes = 42,
                        flagBytes =
                            mapOf(
                                PositionFlag.ALTITUDE to 3,
                                PositionFlag.GEOIDAL_SEPARATION to 2,
                                PositionFlag.DOP to 3,
                                PositionFlag.HVDOP to 3,
                                PositionFlag.SATINVIEW to 3,
                                PositionFlag.SEQ_NO to 4,
                                PositionFlag.TIMESTAMP to 5,
                                PositionFlag.HEADING to 6,
                                PositionFlag.SPEED to 2,
                            ),
                    ),
            )
        assertEquals(expected, default)
        assertEquals(listOf("EU"), default.regions["EU_868"])
    }

    @Test
    fun `a profile survives a round trip`() {
        val edited = default.copy(tcpPort = 5000, minFirmware = "2.7.27")
        assertEquals(AppResult.Ok(edited), ProtocolProfile.fromJson(edited.toJson()))
        assertNotEquals(default, edited)
    }

    @TestFactory
    fun `an invalid value is reported with its field`(): List<DynamicTest> =
        listOf(
            "schemaVersion" to default.copy(schemaVersion = 2),
            "bleServiceUuid" to default.copy(bleServiceUuid = "6ba1b218"),
            "bleToRadioUuid" to default.copy(bleToRadioUuid = ""),
            "bleFromRadioUuid" to default.copy(bleFromRadioUuid = default.bleFromRadioUuid + "0"),
            "bleFromNumUuid" to default.copy(bleFromNumUuid = default.bleFromNumUuid.replace('e', 'z')),
            "bleMtu" to default.copy(bleMtu = 22),
            "gattTimeoutSec" to default.copy(gattTimeoutSec = 0),
            "frameStart" to default.copy(frameStart = listOf(0x94)),
            "frameStart" to default.copy(frameStart = listOf(0x94, 256)),
            "maxFrameBytes" to default.copy(maxFrameBytes = 1),
            "tcpPort" to default.copy(tcpPort = 65_536),
            "serialBaudRate" to default.copy(serialBaudRate = 0),
            "serialHeartbeatSec" to default.copy(serialHeartbeatSec = -1),
            "handshakeInactivitySec" to default.copy(handshakeInactivitySec = 4),
            "handshakeMaxSec" to default.copy(handshakeMaxSec = 601),
            "restartWithinSec" to default.copy(restartWithinSec = 0),
            "handshakeMaxSec" to default.copy(handshakeInactivitySec = 60, handshakeMaxSec = 30),
            "minFirmware" to default.copy(minFirmware = "2.5"),
            "lastTestedFirmware" to default.copy(lastTestedFirmware = "alpha"),
            "degreesPerUnit" to default.copy(degreesPerUnit = 0.0),
            "channelKeyBytes" to default.copy(channelKeyBytes = 1),
            "channelNameMaxBytes" to default.copy(channelNameMaxBytes = 0),
            "nodeNameMaxBytes" to default.copy(nodeNameMaxBytes = 0),
            "nodeShortNameMaxBytes" to default.copy(nodeShortNameMaxBytes = 256),
            "maxAdminKeys" to default.copy(maxAdminKeys = 0),
            "factoryPin" to default.copy(factoryPin = "12345"),
            "regions" to default.copy(regions = emptyMap()),
            "regions" to default.copy(regions = default.regions + (" " to emptyList())),
            "broadcastAddress" to default.copy(broadcastAddress = -1),
            "preambleSymbols" to default.copy(preambleSymbols = 0),
            "positionPacket" to default.copy(positionPacket = PositionPacket(bytes = 256, emptyMap())),
            "positionPacket" to default.copy(positionPacket = PositionPacket(1, mapOf(PositionFlag.SPEED to -1))),
        ).map { (field, profile) ->
            dynamicTest(field) {
                assertEquals(AppResult.Err(AppError.InvalidInput(field)), ProtocolProfile.fromJson(profile.toJson()))
            }
        }

    @TestFactory
    fun `the limits are also good`(): List<DynamicTest> =
        listOf(
            "bleMtu" to listOf(23, 517).map { default.copy(bleMtu = it) },
            "gattTimeoutSec" to listOf(1, 600).map { default.copy(gattTimeoutSec = it) },
            "frameStart" to listOf(default.copy(frameStart = listOf(0, 0xFF))),
            "maxFrameBytes" to listOf(64, 0xFFFF).map { default.copy(maxFrameBytes = it) },
            "tcpPort" to listOf(1, 0xFFFF).map { default.copy(tcpPort = it) },
            "serialBaudRate" to listOf(1_200, 4_000_000).map { default.copy(serialBaudRate = it) },
            "serialHeartbeatSec" to listOf(1, 600).map { default.copy(serialHeartbeatSec = it) },
            "handshake" to listOf(5, 600).map { default.copy(handshakeInactivitySec = it, handshakeMaxSec = it) },
            "restartWithinSec" to listOf(1, 600).map { default.copy(restartWithinSec = it) },
            "degreesPerUnit" to listOf(default.copy(degreesPerUnit = 1.0)),
            "channelKeyBytes" to listOf(16, 32).map { default.copy(channelKeyBytes = it) },
            "channelNameMaxBytes" to listOf(1, 0xFF).map { default.copy(channelNameMaxBytes = it) },
            "nodeNameMaxBytes" to listOf(1, 0xFF).map { default.copy(nodeNameMaxBytes = it) },
            "nodeShortNameMaxBytes" to listOf(1, 0xFF).map { default.copy(nodeShortNameMaxBytes = it) },
            "maxAdminKeys" to listOf(1, 0xFF).map { default.copy(maxAdminKeys = it) },
            "broadcastAddress" to listOf(0, 0xFFFF_FFFF).map { default.copy(broadcastAddress = it) },
            "preambleSymbols" to listOf(6, 0xFFFF).map { default.copy(preambleSymbols = it) },
            "positionPacket" to
                listOf(1, 0xFF).map {
                    default.copy(positionPacket = PositionPacket(it, mapOf(PositionFlag.SPEED to 0)))
                },
        ).flatMap { (field, profiles) ->
            profiles.map {
                dynamicTest(
                    field,
                ) { assertEquals(AppResult.Ok(it), ProtocolProfile.fromJson(it.toJson())) }
            }
        }

    @Test
    fun `malformed JSON is reported with its field`() {
        fun errorOf(text: String) = (ProtocolProfile.fromJson(text) as AppResult.Err).error
        val json = default.toJson()
        assertEquals(AppError.InvalidInput("tcpPort"), errorOf(json.replace("4403", "\"http\"")))
        assertEquals(AppError.InvalidInput("tcpPort"), errorOf(json.replace(Regex("\"tcpPort\": 4403,"), "")))
        assertEquals(AppError.InvalidInput("tcpProt"), errorOf(json.replace("tcpPort", "tcpProt")))
        assertEquals(AppError.InvalidInput("json"), errorOf("not json"))
    }
}
