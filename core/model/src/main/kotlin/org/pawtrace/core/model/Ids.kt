package org.pawtrace.core.model

/** Identifies a [Subject]. */
@JvmInline
public value class SubjectId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies a [Species]. */
@JvmInline
public value class SpeciesId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies a [SubjectGroup]. */
@JvmInline
public value class GroupId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies an [Outing]. */
@JvmInline
public value class OutingId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies a saved [Gateway]. */
@JvmInline
public value class GatewayId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies an [AlertRule]. */
@JvmInline
public value class RuleId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies an [AlertEvent]. */
@JvmInline
public value class AlertEventId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies a [Geofence]. */
@JvmInline
public value class GeofenceId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies a [UserMarker]. */
@JvmInline
public value class MarkerId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Identifies a [MapSource]. */
@JvmInline
public value class MapSourceId(
    public val value: String,
) {
    init {
        requireId(value)
    }

    public companion object {
        /** Of the maps that the user brings in a file. No source has it, so they are never updated. */
        public val FILE: MapSourceId = MapSourceId("file")
    }
}

/** Identifies an [OfflineRegion]. */
@JvmInline
public value class RegionId(
    public val value: String,
) {
    init {
        requireId(value)
    }
}

/** Number of a node in the mesh: an unsigned 32-bit integer, written by Meshtastic as `!a1b2c3d4`. */
@JvmInline
public value class NodeNum(
    public val value: Long,
) {
    init {
        require(value in 1..MAX) { "Node number out of range" }
    }

    /** Text form used by Meshtastic. */
    public val userId: String
        get() = "!" + value.toString(HEX).padStart(HEX_DIGITS, '0')

    public companion object {
        // 0xFFFFFFFF is the broadcast address, not a node.
        private const val MAX = 0xFFFF_FFFEL
        private const val HEX = 16
        private const val HEX_DIGITS = 8

        /** The opposite of [userId], or `null` if [text] is not one. */
        public fun ofUserId(text: String): NodeNum? =
            text
                .takeIf { it.startsWith("!") }
                ?.drop(1)
                ?.toLongOrNull(HEX)
                ?.takeIf { it in 1..MAX }
                ?.let(::NodeNum)
    }
}

private fun requireId(value: String) = require(value.isNotBlank()) { "Blank identifier" }
