package org.pawtrace.feature.settings.protocol

import org.pawtrace.feature.settings.R

/** What each value of the profile is, by its name in the document. */
internal val FieldTitles: Map<String, Int> =
    mapOf(
        "bleServiceUuid" to R.string.profile_ble_service_uuid,
        "bleToRadioUuid" to R.string.profile_ble_to_radio_uuid,
        "bleFromRadioUuid" to R.string.profile_ble_from_radio_uuid,
        "bleFromNumUuid" to R.string.profile_ble_from_num_uuid,
        "bleMtu" to R.string.profile_ble_mtu,
        "gattTimeoutSec" to R.string.profile_gatt_timeout_sec,
        "frameStart" to R.string.profile_frame_start,
        "maxFrameBytes" to R.string.profile_max_frame_bytes,
        "tcpPort" to R.string.profile_tcp_port,
        "serialBaudRate" to R.string.profile_serial_baud_rate,
        "serialHeartbeatSec" to R.string.profile_serial_heartbeat_sec,
        "handshakeInactivitySec" to R.string.profile_handshake_inactivity_sec,
        "handshakeMaxSec" to R.string.profile_handshake_max_sec,
        "restartWithinSec" to R.string.profile_restart_within_sec,
        "minFirmware" to R.string.profile_min_firmware,
        "lastTestedFirmware" to R.string.profile_last_tested_firmware,
        "degreesPerUnit" to R.string.profile_degrees_per_unit,
        "channelKeyBytes" to R.string.profile_channel_key_bytes,
        "channelNameMaxBytes" to R.string.profile_channel_name_max_bytes,
        "nodeNameMaxBytes" to R.string.profile_node_name_max_bytes,
        "nodeShortNameMaxBytes" to R.string.profile_node_short_name_max_bytes,
        "maxAdminKeys" to R.string.profile_max_admin_keys,
        "factoryPin" to R.string.profile_factory_pin,
        "regions" to R.string.profile_regions,
        "broadcastAddress" to R.string.profile_broadcast_address,
        "preambleSymbols" to R.string.profile_preamble_symbols,
        "positionPacket" to R.string.profile_position_packet,
    )
