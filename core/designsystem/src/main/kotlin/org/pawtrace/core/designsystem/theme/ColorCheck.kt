package org.pawtrace.core.designsystem.theme

import org.pawtrace.core.model.ColorArgb
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Tells if the colour of an animal can be seen over the map, whose background depends on the theme
 * (RF-ANI-06).
 */
class ColorCheck(
    private val backgrounds: Collection<ColorArgb>,
) {
    /** It has at least the contrast that WCAG 2.2 asks of graphics, 3:1, over every background. */
    fun isVisible(color: ColorArgb): Boolean =
        backgrounds.all { contrast(color.luminance(), it.luminance()) >= MIN_CONTRAST }

    /**
     * The visible colour that looks most like this one, which is the same if it is already visible. It is
     * `null` if the backgrounds leave no room for any.
     */
    fun similarTo(color: ColorArgb): ColorArgb? =
        (0..STEPS).firstNotNullOfOrNull { step ->
            val amount = step.toDouble() / STEPS
            listOf(BLACK, WHITE).map { color.mixedWith(it, amount) }.find(::isVisible)
        }

    private companion object {
        const val MIN_CONTRAST = 3.0

        /** Small enough for nobody to see the difference between two of them. */
        const val STEPS = 100
        val BLACK = ColorArgb(0xFF00_0000)
        val WHITE = ColorArgb(0xFFFF_FFFF)
    }
}

/** From 1, the same, to 21, black over white. */
private fun contrast(
    one: Double,
    other: Double,
): Double = (maxOf(one, other) + FLARE) / (minOf(one, other) + FLARE)

/** How bright it looks, from 0 to 1. */
private fun ColorArgb.luminance(): Double =
    RED_WEIGHT * linear(RED) + GREEN_WEIGHT * linear(GREEN) + BLUE_WEIGHT * linear(BLUE)

private fun ColorArgb.linear(shift: Int): Double {
    val channel = channel(shift).toDouble() / CHANNEL_MAX
    return if (channel <= LINEAR_UNTIL) channel / LINEAR_SLOPE else ((channel + OFFSET) / (1 + OFFSET)).pow(GAMMA)
}

private fun ColorArgb.channel(shift: Int): Long = value shr shift and CHANNEL_MAX

/** @param amount how much of the [other] it has, from 0 to 1. */
private fun ColorArgb.mixedWith(
    other: ColorArgb,
    amount: Double,
): ColorArgb =
    ColorArgb(
        listOf(RED, GREEN, BLUE).fold(OPAQUE) { mixed, shift ->
            val channel = channel(shift) + (other.channel(shift) - channel(shift)) * amount
            mixed or (channel.roundToLong() shl shift)
        },
    )

private const val OPAQUE = 0xFF00_0000L
private const val CHANNEL_MAX = 0xFFL
private const val RED = 16
private const val GREEN = 8
private const val BLUE = 0

// From the definitions of relative luminance and of contrast ratio of WCAG 2.2.
private const val RED_WEIGHT = 0.2126
private const val GREEN_WEIGHT = 0.7152
private const val BLUE_WEIGHT = 0.0722
private const val LINEAR_UNTIL = 0.04045
private const val LINEAR_SLOPE = 12.92
private const val OFFSET = 0.055
private const val GAMMA = 2.4
private const val FLARE = 0.05
