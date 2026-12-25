package org.pawtrace.core.domain.protocol

/** What [ProtocolProfileValidator] accepts. */
internal object ProtocolLimits {
    object Defaults {
        /** From the smallest MTU of Bluetooth LE to the largest one of Android. */
        val MTU = 23..517
        val TIMEOUT_SEC = 1..600
        val HANDSHAKE_SEC = 5..600
        val BYTE = 0..0xFF
        const val FRAME_START_BYTES = 2
        val FRAME_BYTES = 64..0xFFFF
        val PORT = 1..0xFFFF
        val BAUD_RATE = 1_200..4_000_000
        val ADDRESS = 0L..0xFFFF_FFFFL

        /** Those of AES. */
        val CHANNEL_KEY_BYTES = listOf(16, 32)
        val NAME_BYTES = 1..0xFF
        val ADMIN_KEYS = 1..0xFF
        val PREAMBLE_SYMBOLS = 6..0xFFFF

        /** That of LoRa. */
        val PACKET_BYTES = 1..0xFF
    }
}
