package org.pawtrace.core.domain.settings

import org.pawtrace.core.domain.subject.SubjectSetting
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SubjectOverrides

/** Where an effective value comes from, so that the interface can say it (RF-ANI-03). */
public enum class ValueOrigin {
    ANIMAL,
    SPECIES,
    GLOBAL,
}

public data class EffectiveValue<out T>(
    public val value: T,
    public val origin: ValueOrigin,
)

/** The settings that apply to one subject: its own values, then those of its species, then the global ones. */
public class EffectiveSubjectSettings(
    overrides: SubjectOverrides,
    species: Species?,
    global: AppSettings,
) {
    public val expectedIntervalSec: EffectiveValue<Int> =
        global.resolve(Defaults.FRESH_EXPECTED_INTERVAL_SEC, overrides.expectedIntervalSec)

    public val staleAfterIntervals: EffectiveValue<Int> =
        global.resolve(Defaults.FRESH_STALE_AFTER_INTERVALS, overrides.staleAfterIntervals)

    public val lostAfterIntervals: EffectiveValue<Int> =
        global.resolve(Defaults.FRESH_LOST_AFTER_INTERVALS, overrides.lostAfterIntervals)

    public val leashDistanceM: EffectiveValue<Int> =
        global.resolve(Defaults.ALERT_LEASH_DISTANCE_M, overrides.leashDistanceM)

    public val lowBatteryPct: EffectiveValue<Int> =
        global.resolve(Defaults.ALERT_LOW_BATTERY_PCT, overrides.lowBatteryPct)

    public val outingModeEnabled: EffectiveValue<Boolean> =
        global.resolve(Defaults.CMD_OUTING_MODE_ENABLED, overrides.outingModeEnabled)

    public val maxSpeedKmh: EffectiveValue<Int> =
        global.resolve(Defaults.STATS_MAX_SPEED_KMH, species?.maxSpeedKmh, ValueOrigin.SPECIES)

    /** The value of any of the numbers that an animal can change, and where it comes from. */
    public operator fun get(setting: SubjectSetting): EffectiveValue<Int> =
        when (setting) {
            SubjectSetting.EXPECTED_INTERVAL -> expectedIntervalSec
            SubjectSetting.STALE_AFTER -> staleAfterIntervals
            SubjectSetting.LOST_AFTER -> lostAfterIntervals
            SubjectSetting.LEASH_DISTANCE -> leashDistanceM
            SubjectSetting.LOW_BATTERY -> lowBatteryPct
        }

    /** A value that the setting does not accept counts as missing. */
    private fun <T : Any> AppSettings.resolve(
        setting: Setting<T>,
        own: T?,
        origin: ValueOrigin = ValueOrigin.ANIMAL,
    ): EffectiveValue<T> =
        if (own != null && setting.accepts(own)) {
            EffectiveValue(own, origin)
        } else {
            EffectiveValue(get(setting), ValueOrigin.GLOBAL)
        }
}
