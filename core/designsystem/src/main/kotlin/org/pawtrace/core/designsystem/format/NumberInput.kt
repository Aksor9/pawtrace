package org.pawtrace.core.designsystem.format

import androidx.annotation.StringRes
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** What a number of the settings measures. It is always stored in the metric unit. */
enum class Measure(
    @param:StringRes private val metric: Int,
    @param:StringRes private val imperial: Int = metric,
    /** How much of what is stored makes one of what is written. */
    internal val imperialFactor: Double = 1.0,
) {
    DISTANCE(R.string.measure_meters, R.string.measure_feet, METERS_PER_FOOT),
    SPEED(R.string.measure_kmh, R.string.measure_mph, METERS_PER_MILE / METERS_PER_KILOMETER),
    SECONDS(R.string.measure_seconds),
    MINUTES(R.string.measure_minutes),
    POSITIONS(R.string.measure_positions),
    PERCENT(R.string.measure_percent),
    KILOMETERS(R.string.measure_kilometers, R.string.measure_miles, METERS_PER_MILE / METERS_PER_KILOMETER),
    MILLISECONDS(R.string.measure_milliseconds),
    HOURS(R.string.measure_hours),
    DAYS(R.string.measure_days),
    MEGABYTES(R.string.measure_megabytes),
    BYTES(R.string.measure_bytes),
    DECIBELS(R.string.measure_decibels),
    DBM(R.string.measure_dbm),
    BITS(R.string.measure_bits),
    TIMES(R.string.measure_times),

    /** It counts something that its name already says. */
    NUMBER(R.string.measure_number),
    ;

    /** Its name, for the field where the user writes it. */
    @StringRes
    fun labelIn(units: Units): Int = if (units == Units.IMPERIAL) imperial else metric
}

/** How the user writes a value, which is not always how it is stored: distances can be in feet. */
class NumberInput(
    measure: Measure,
    private val stored: IntRange,
    units: Units,
) {
    private val factor = if (units == Units.IMPERIAL) measure.imperialFactor else 1.0

    @StringRes
    val unit: Int = measure.labelIn(units)

    /** What can be written. */
    val range: IntRange = ceil(stored.first / factor).toInt()..floor(stored.last / factor).toInt()

    fun write(value: Int): String = (value / factor).roundToInt().toString()

    /** `null` if it is not a number or it is out of [range]. */
    fun read(text: String): Int? =
        text
            .trim()
            .toIntOrNull()
            ?.takeIf { it in range }
            ?.let { (it * factor).roundToInt() }
            ?.coerceIn(stored)
}
