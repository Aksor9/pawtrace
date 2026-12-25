package org.pawtrace.feature.settings.entry

import androidx.annotation.StringRes
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.designsystem.format.NumberInput
import org.pawtrace.core.domain.settings.DecimalSetting
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.domain.settings.Units
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** How the user writes a number, which is not always how the app stores it: distances can be in feet. */
internal interface ValueInput {
    @get:StringRes
    val label: Int
    val first: String
    val last: String

    /** What was stored, to write it again. */
    fun write(text: String): String

    /** What to store, or `null` if it is not valid. */
    fun read(written: String): String?
}

internal class WholeInput(
    setting: IntSetting,
    measure: Measure,
    units: Units,
) : ValueInput {
    private val input = NumberInput(measure, setting.range, units)

    override val label = input.unit
    override val first = input.range.first.toString()
    override val last = input.range.last.toString()

    override fun write(text: String): String = input.write(text.toInt())

    override fun read(written: String): String? = input.read(written)?.toString()
}

/** Always as it is stored, because only factors and one speed have decimals. */
internal class DecimalInput(
    private val setting: DecimalSetting,
    measure: Measure,
    locale: Locale,
) : ValueInput {
    private val format = DecimalFormat("0.##", DecimalFormatSymbols.getInstance(locale))

    override val label = measure.labelIn(Units.METRIC)
    override val first: String = format.format(setting.range.start)
    override val last: String = format.format(setting.range.endInclusive)

    override fun write(text: String): String = format.format(text.toDouble())

    /** With a comma or a point: the keyboard of the phone does not always have that of its language. */
    override fun read(written: String): String? =
        written
            .trim()
            .replace(',', '.')
            .let(setting::decode)
            ?.let(setting::encode)
}
