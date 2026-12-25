package org.pawtrace.core.mesh.protocol

import org.junit.Test
import org.meshtastic.proto.Config.LoRaConfig
import org.meshtastic.proto.Config.LoRaConfig.ModemPreset
import org.meshtastic.proto.Config.LoRaConfig.RegionCode
import org.meshtastic.proto.Data
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.RadioSettings
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RadioParametersTest {
    private fun radio(change: LoRaConfig.Builder.() -> Unit) =
        LoRaConfig
            .Builder()
            .apply(change)
            .build()
            .radioSettings()

    @Test
    fun `the preset says how the mesh talks, and the region for how long`() {
        val slow =
            radio {
                use_preset = true
                modem_preset = ModemPreset.LONG_SLOW
                region = RegionCode.EU_868
                // The firmware ignores these two.
                bandwidth = 500
                spread_factor = 7
            }
        assertEquals(RadioSettings(125.0, spreadingFactor = 12, codingRate = 8, dutyCycle = 0.1), slow)
        val american =
            radio {
                use_preset = true
                region = RegionCode.US
                coding_rate = 8
            }
        assertEquals(RadioSettings(250.0, spreadingFactor = 11, codingRate = 8), american)
        assertNull(american.dutyCycle)
    }

    @Test
    fun `a mesh can have its own parameters`() {
        val own =
            radio {
                region = RegionCode.EU_868
                bandwidth = 62
                spread_factor = 9
                coding_rate = 6
            }
        assertEquals(RadioSettings(62.5, spreadingFactor = 9, codingRate = 6, dutyCycle = 0.1), own)
    }

    /** The estimates must not depend on numbers that someone counted by hand. */
    @Test
    fun `a position takes what the profile says`() {
        val packet = DefaultProtocolProfile.value.positionPacket
        val plain = sizeOf()
        assertEquals(plain, packet.bytes)
        PositionFlag.entries.filter { it != PositionFlag.ALTITUDE_MSL }.forEach { flag ->
            assertEquals(sizeOf(flag) - plain, packet.bytesWith(setOf(flag)) - plain, flag.name)
        }
        // It changes which height it is, and not the size.
        assertEquals(plain, packet.bytesWith(setOf(PositionFlag.ALTITUDE_MSL)))
    }

    /** A packet in the air, as the firmware 2.7 and 2.8 make it in the mountains of Europe. */
    private fun sizeOf(flag: PositionFlag? = null): Int {
        val position = Position.Builder().apply { everywhere() }
        flag?.let { position.add(it) }
        val data =
            Data
                .Builder()
                .apply {
                    portnum = PortNum.POSITION_APP
                    payload = position.build().encodeByteString()
                    bitfield = 1
                }.build()
        return HEADER_BYTES + data.encode().size
    }

    private fun Position.Builder.everywhere() {
        latitude_i = 426_512_345
        longitude_i = 5_123_456
        time = START.epochSeconds.toInt()
        location_source = Position.LocSource.LOC_INTERNAL
        precision_bits = 32
    }

    private fun Position.Builder.add(flag: PositionFlag) =
        when (flag) {
            PositionFlag.ALTITUDE, PositionFlag.ALTITUDE_MSL -> altitude = 1834

            PositionFlag.GEOIDAL_SEPARATION -> altitude_geoidal_separation = 52

            PositionFlag.DOP -> PDOP = 145

            // It only counts together with DOP, and then there are two numbers instead of one.
            PositionFlag.HVDOP -> HDOP = 145

            PositionFlag.SATINVIEW -> sats_in_view = 11

            PositionFlag.SEQ_NO -> seq_number = 300

            PositionFlag.TIMESTAMP -> timestamp = START.epochSeconds.toInt()

            PositionFlag.HEADING -> ground_track = 27_000_000

            PositionFlag.SPEED -> ground_speed = 5
        }

    private companion object {
        /** Sender, recipient, identifier, hops, channel, next hop and relay. It travels without encryption. */
        const val HEADER_BYTES = 16
    }
}
