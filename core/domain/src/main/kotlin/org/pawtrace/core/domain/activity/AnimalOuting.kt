package org.pawtrace.core.domain.activity

import org.pawtrace.core.model.Outing

/** What an animal did in one of its finished outings. */
public data class AnimalOuting(
    public val outing: Outing,
    public val stats: ActivityStats,
)

public enum class RecordKind { DISTANCE, GAIN, SPEED, FARTHEST }

/** The best that an animal has done (RF-EST-09). */
public data class ActivityRecord(
    public val kind: RecordKind,
    /** In metres, or in km/h if it is a speed. */
    public val value: Double,
    /** The first one in which it was done. */
    public val by: AnimalOuting,
)

/** In the order of [RecordKind], without what nobody knows. */
public fun List<AnimalOuting>.records(): List<ActivityRecord> {
    val oldestFirst = sortedBy { it.outing.startedAt }
    return RecordKind.entries.mapNotNull { kind ->
        oldestFirst
            .mapNotNull { one -> kind.valueOf(one.stats)?.let { ActivityRecord(kind, it, one) } }
            .filter { it.value > 0 }
            .maxByOrNull { it.value }
    }
}

private fun RecordKind.valueOf(stats: ActivityStats): Double? =
    when (this) {
        RecordKind.DISTANCE -> stats.distanceM
        RecordKind.GAIN -> stats.climb?.gainM
        RecordKind.SPEED -> stats.maxSpeedKmh
        RecordKind.FARTHEST -> stats.farthestM
    }
