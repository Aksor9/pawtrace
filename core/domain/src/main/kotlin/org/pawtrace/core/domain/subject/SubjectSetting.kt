package org.pawtrace.core.domain.subject

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.model.SubjectOverrides

/** The numbers that an animal can have for itself, in the order of its form (RF-ANI-03). */
public enum class SubjectSetting(
    public val setting: IntSetting,
) {
    EXPECTED_INTERVAL(Defaults.FRESH_EXPECTED_INTERVAL_SEC),
    STALE_AFTER(Defaults.FRESH_STALE_AFTER_INTERVALS),
    LOST_AFTER(Defaults.FRESH_LOST_AFTER_INTERVALS),
    LEASH_DISTANCE(Defaults.ALERT_LEASH_DISTANCE_M),
    LOW_BATTERY(Defaults.ALERT_LOW_BATTERY_PCT),
}

/** Its own value, or `null` if it uses the global one. */
public operator fun SubjectOverrides.get(setting: SubjectSetting): Int? =
    when (setting) {
        SubjectSetting.EXPECTED_INTERVAL -> expectedIntervalSec
        SubjectSetting.STALE_AFTER -> staleAfterIntervals
        SubjectSetting.LOST_AFTER -> lostAfterIntervals
        SubjectSetting.LEASH_DISTANCE -> leashDistanceM
        SubjectSetting.LOW_BATTERY -> lowBatteryPct
    }

/** The same with another value. `null` goes back to the global one. */
public fun SubjectOverrides.with(
    setting: SubjectSetting,
    value: Int?,
): SubjectOverrides =
    when (setting) {
        SubjectSetting.EXPECTED_INTERVAL -> copy(expectedIntervalSec = value)
        SubjectSetting.STALE_AFTER -> copy(staleAfterIntervals = value)
        SubjectSetting.LOST_AFTER -> copy(lostAfterIntervals = value)
        SubjectSetting.LEASH_DISTANCE -> copy(leashDistanceM = value)
        SubjectSetting.LOW_BATTERY -> copy(lowBatteryPct = value)
    }
