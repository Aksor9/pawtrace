package org.pawtrace.core.domain.search

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.hardware.BatteryProfile
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.interval.outingIntervals
import org.pawtrace.core.domain.interval.searchIntervals
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.AnimalRecord
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** What it takes to make some collars faster (SDD §9.8). Everything is an estimate. */
public data class FasterCost(
    /** How often they will speak. */
    public val interval: Duration,
    /** `null` if the gateway has not said how the mesh talks. */
    public val radio: RadioCost? = null,
    /** Of the collar that lasts less, or `null` if nobody knows enough about any. */
    public val battery: BatteryCost? = null,
)

public data class RadioCost(
    /** For how long each position takes the channel. */
    public val airtime: Duration,
    /** How much of the time each collar talks, from 0 to 1. */
    public val share: Double,
    /** How much of the time all of them do. Meanwhile, nobody else in the mesh can talk. */
    public val total: Double,
    /** How much each one may, or `null` if its region has no limit. */
    public val limit: Double? = null,
) {
    /** A collar goes quiet when it reaches it, so it would be slower than now. */
    public val isOverLimit: Boolean get() = limit != null && share > limit
}

/** From the charge that it has now until it is empty. */
public data class BatteryCost(
    /** As it is now. */
    public val usual: Duration,
    /** At least, with the faster intervals. */
    public val faster: Duration,
)

/** Says what a faster collar costs before the user decides it. */
public class FasterCosts(
    private val animals: AnimalRecords,
    private val telemetry: TelemetryRepository,
    private val gateway: MeshGateway,
    private val hardware: HardwareRegistry,
    private val protocol: ProtocolProfile,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /** @param id the animal to look for, or `null` for all. */
    public suspend fun ofSearch(id: SubjectId? = null): FasterCost {
        val current = settings.settings.first()
        val all = animals.all.first().filter { it.tracker != null && (id == null || it.subject.id == id) }
        return costOf(all, current.searchIntervals, current)
    }

    /** @param collar the one that will be faster during the outings, whether an animal wears it already or not. */
    public suspend fun ofOuting(collar: NodeNum?): FasterCost {
        val current = settings.settings.first()
        val worn = animals.all.first().filter { it.tracker != null && it.tracker.num == collar }
        return costOf(worn, current.outingIntervals, current)
    }

    /** @param all without any, the cost of one that is as the template says. */
    private suspend fun costOf(
        all: List<AnimalRecord>,
        intervals: TrackerIntervals,
        current: AppSettings,
    ): FasterCost {
        val interval = intervals.positionSec.seconds
        val radio = (gateway.connectionState.value as? ConnectionState.Ready)?.gateway?.radio
        val sizes = all.map { it.packetBytes(current) }.ifEmpty { listOf(current.templatePacketBytes()) }
        val airtimes = sizes.map { radio?.airtimeOf(it, protocol.preambleSymbols) }
        val known = airtimes.filterNotNull()
        return FasterCost(
            interval = interval,
            radio =
                known.maxOrNull()?.let { longest ->
                    RadioCost(longest, longest / interval, known.sumOf { it / interval }, radio?.dutyCycle)
                },
            battery =
                all
                    .zip(airtimes) { animal, airtime -> batteryOf(animal, airtime, interval, current) }
                    .filterNotNull()
                    .minByOrNull { it.faster },
        )
    }

    /** A collar that nobody configured sends only where it is, and one from the template sends all that it asks. */
    private fun AnimalRecord.packetBytes(current: AppSettings): Int {
        val last = recent.firstOrNull { it.source != PositionSource.NODEDB }
        val isPlain = last != null && listOf(last.altitudeM, last.pdop, last.satellitesInView).all { it == null }
        return if (isPlain) protocol.positionPacket.bytesWith(emptySet()) else current.templatePacketBytes()
    }

    private fun AppSettings.templatePacketBytes(): Int =
        protocol.positionPacket.bytesWith(get(Defaults.TPL_TRACKER_POSITION_FLAGS))

    private suspend fun batteryOf(
        animal: AnimalRecord,
        airtime: Duration?,
        interval: Duration,
        current: AppSettings,
    ): BatteryCost? {
        val tracker = animal.tracker ?: return null
        val battery = hardware.capabilitiesOf(tracker.hwModel).getOrNull()?.battery
        val since = clock.now() - current[Defaults.SEARCH_BATTERY_TREND_MAX_HOURS].hours
        val trend = batteryTrend(telemetry.history(tracker.num, since).first(), battery, current)
        val usualInterval = animal.pace(current).interval
        val more = airtime?.let { (it / interval - it / usualInterval).coerceAtLeast(0.0) }
        return if (trend == null || battery == null || more == null) null else trend.costWith(more, battery)
    }

    /**
     * What it uses now, plus the radio, plus the GPS as if it had been off until now. It was not, so it lasts more
     * than this.
     *
     * @param moreRadio from 0 to 1, how much more of the time it talks.
     */
    private fun BatteryTrend.costWith(
        moreRadio: Double,
        battery: BatteryProfile,
    ): BatteryCost? {
        val transmitMa = battery.transmitMa
        val gpsMa = battery.gpsMa
        if (transmitMa == null || gpsMa == null) return null
        val fasterPctPerHour = pctPerHour + battery.pctPerHour(transmitMa * moreRadio + gpsMa)
        return BatteryCost((levelPct / pctPerHour).hours, (levelPct / fasterPctPerHour).hours)
    }
}
