package org.pawtrace.core.model

/** An opaque colour, as 0xAARRGGBB. */
@JvmInline
public value class ColorArgb(
    public val value: Long,
) {
    init {
        require(value in OPAQUE_BLACK..OPAQUE_WHITE) { "Expected an opaque ARGB colour" }
    }

    /** As `#RRGGBB`, which is how files and other programs write it. */
    public val hex: String get() = "#" + (value - OPAQUE_BLACK).toString(HEX).uppercase().padStart(DIGITS, '0')

    public companion object {
        private const val OPAQUE_BLACK = 0xFF00_0000L
        private const val OPAQUE_WHITE = 0xFFFF_FFFFL
        private const val HEX = 16
        private const val DIGITS = 6
        private val PATTERN = Regex("#[0-9A-Fa-f]{$DIGITS}")

        /** `null` if [text] is something else. */
        public fun ofHex(text: String): ColorArgb? =
            text.takeIf(PATTERN::matches)?.let { ColorArgb(OPAQUE_BLACK + it.drop(1).toLong(HEX)) }
    }
}

/** An animal, or anything else that wears a tracker (SDD §3). */
public data class Subject(
    public val id: SubjectId,
    public val name: String,
    public val speciesId: SpeciesId,
    public val color: ColorArgb,
    public val iconKey: String,
    public val photoUri: String? = null,
    public val notes: String = "",
    public val identification: String = "",
    public val overrides: SubjectOverrides = SubjectOverrides(),
    public val archived: Boolean = false,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(iconKey.isNotBlank()) { "Blank icon" }
    }
}

/** Settings that a subject changes for itself. `null` inherits the global value (RF-ANI-03). */
public data class SubjectOverrides(
    public val expectedIntervalSec: Int? = null,
    public val staleAfterIntervals: Int? = null,
    public val lostAfterIntervals: Int? = null,
    public val leashDistanceM: Int? = null,
    public val lowBatteryPct: Int? = null,
    public val outingModeEnabled: Boolean? = null,
)

/** Entry of the editable species catalogue. */
public data class Species(
    public val id: SpeciesId,
    public val name: String,
    public val iconKey: String,
    /** Speed above which a jump is a GPS error. `null` inherits the global value. */
    public val maxSpeedKmh: Int? = null,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(iconKey.isNotBlank()) { "Blank icon" }
        require(maxSpeedKmh == null || maxSpeedKmh > 0) { "Speed must be positive" }
    }
}

/** A named set of subjects. A subject can be in several groups. */
public data class SubjectGroup(
    public val id: GroupId,
    public val name: String,
    public val members: Set<SubjectId> = emptySet(),
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
    }
}
