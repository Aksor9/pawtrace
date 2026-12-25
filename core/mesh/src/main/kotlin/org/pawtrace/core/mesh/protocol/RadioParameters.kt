package org.pawtrace.core.mesh.protocol

import org.meshtastic.proto.Config
import org.meshtastic.sdk.LoRaFrequency
import org.meshtastic.sdk.LoRaRegionInfo
import org.meshtastic.sdk.modemParams
import org.pawtrace.core.model.RadioSettings

/** The parameters of its preset, or its own ones, with what the law of its region allows. */
internal fun Config.LoRaConfig.radioSettings(): RadioSettings {
    val region = LoRaRegionInfo.forRegion(region)
    val dutyCycle = (region.dutyCyclePercent / WHOLE).takeIf { it < 1 }
    if (!use_preset) {
        val bandwidthKhz = LoRaFrequency.bandwidthKHzForCode(bandwidth)
        return RadioSettings(bandwidthKhz.toDouble(), spread_factor, coding_rate, dutyCycle)
    }
    val preset = modem_preset.modemParams(region.wideLora)
    // The firmware accepts more repetition than that of the preset, and never less.
    val codingRate = maxOf(preset.codingRate, coding_rate)
    return RadioSettings(preset.bandwidthKHz.toDouble(), preset.spreadFactor, codingRate, dutyCycle)
}

private const val WHOLE = 100.0
