package org.pawtrace.core.location

/**
 * What the GPS of the phone knows about the sea level: how high it is above the ellipsoid there, from a GGA
 * sentence of NMEA 0183. `null` for any other sentence, and without a fix.
 */
internal fun geoidSeparationM(sentence: String): Double? {
    val fields = sentence.substringBefore('*').split(',')
    val isFix = fields.first().endsWith("GGA") && fields.getOrNull(QUALITY)?.toIntOrNull() in 1..Int.MAX_VALUE
    // A chip without the model of the sea level writes nothing or a zero.
    return fields.getOrNull(SEPARATION)?.toDoubleOrNull()?.takeIf { isFix && it != 0.0 }
}

private const val QUALITY = 6
private const val SEPARATION = 11
