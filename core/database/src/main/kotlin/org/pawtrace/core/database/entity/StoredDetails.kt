package org.pawtrace.core.database.entity

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.GeofenceTrigger
import kotlin.time.Instant

/** JSON form of what was measured when an alert fired. The names have a version, as in [StoredRule]. */
@Serializable
internal sealed interface StoredDetails {
    fun toModel(): AlertDetails

    @Serializable
    @SerialName("distance/1")
    data class Distance(
        val distanceM: Int,
        val limitM: Int,
        val origin: DistanceOrigin,
        val isTimeApproximate: Boolean,
    ) : StoredDetails {
        override fun toModel() = AlertDetails.Distance(distanceM, limitM, origin, isTimeApproximate)
    }

    @Serializable
    @SerialName("silence/1")
    data class Silence(
        val sinceMs: Long,
    ) : StoredDetails {
        override fun toModel() = AlertDetails.Silence(Instant.fromEpochMilliseconds(sinceMs))
    }

    @Serializable
    @SerialName("battery/1")
    data class BatteryLevel(
        val percent: Int,
    ) : StoredDetails {
        override fun toModel() = AlertDetails.BatteryLevel(percent)
    }

    @Serializable
    @SerialName("crossing/1")
    data class Crossing(
        val geofenceName: String,
        val trigger: GeofenceTrigger,
        val isTimeApproximate: Boolean,
    ) : StoredDetails {
        override fun toModel() = AlertDetails.Crossing(geofenceName, trigger, isTimeApproximate)
    }

    @Serializable
    @SerialName("pace/1")
    data class Pace(
        val kmh: Int,
    ) : StoredDetails {
        override fun toModel() = AlertDetails.Pace(kmh)
    }

    @Serializable
    @SerialName("stillness/1")
    data class Stillness(
        val sinceMs: Long,
        val distanceM: Int?,
        val isTimeApproximate: Boolean,
    ) : StoredDetails {
        override fun toModel() =
            AlertDetails.Stillness(Instant.fromEpochMilliseconds(sinceMs), distanceM, isTimeApproximate)
    }
}

internal fun AlertDetails.toStored(): StoredDetails =
    when (this) {
        is AlertDetails.Distance -> StoredDetails.Distance(distanceM, limitM, origin, isTimeApproximate)
        is AlertDetails.Silence -> StoredDetails.Silence(since.toEpochMilliseconds())
        is AlertDetails.BatteryLevel -> StoredDetails.BatteryLevel(percent)
        is AlertDetails.Crossing -> StoredDetails.Crossing(geofenceName, trigger, isTimeApproximate)
        is AlertDetails.Pace -> StoredDetails.Pace(kmh)
        is AlertDetails.Stillness -> StoredDetails.Stillness(since.toEpochMilliseconds(), distanceM, isTimeApproximate)
    }
