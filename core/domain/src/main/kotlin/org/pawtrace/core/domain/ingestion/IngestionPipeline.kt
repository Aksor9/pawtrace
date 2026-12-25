package org.pawtrace.core.domain.ingestion

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Telemetry
import kotlin.time.Duration.Companion.seconds

/**
 * Stores what arrives from the mesh (SDD §11.3). The rest of the app sees it in the repositories, and
 * only once it is stored (RNF-REL-01).
 */
public class IngestionPipeline(
    private val positions: PositionRepository,
    private val nodes: NodeRepository,
    private val telemetry: TelemetryRepository,
    private val attribution: PositionAttribution,
    private val settings: SettingsRepository,
    private val logger: Logger,
) {
    private val window = DedupWindow()
    private val counters = MutableStateFlow(IngestionStatistics())

    public val statistics: StateFlow<IngestionStatistics> = counters.asStateFlow()

    /**
     * Processes [events] one by one, in order, until they end. Call it once per gateway, and before
     * connecting: the handshake already brings nodes and positions.
     */
    public suspend fun run(events: Flow<MeshEvent>): Unit =
        events.collect { event ->
            when (event) {
                is MeshEvent.PositionReceived -> {
                    val outcome = ingest(event.fix)
                    counters.update { it.plus(outcome) }
                }

                is MeshEvent.NodeUpdated -> {
                    nodes.update(event.node).logFailure("node")
                }

                is MeshEvent.TelemetryReceived -> {
                    ingest(event.telemetry)
                }

                is MeshEvent.AdministratorsReported -> {
                    nodes.saveAdministrators(event.node, event.keys).logFailure("list of administrators")
                }

                is MeshEvent.BluetoothReported -> {
                    nodes.saveBluetooth(event.node, event.access.state).logFailure("Bluetooth of a collar")
                }

                is MeshEvent.PacketIgnored -> {
                    counters.update { it.plus(event.reason) }
                }

                is MeshEvent.CommandResult, is MeshEvent.QueueReported, is MeshEvent.IntervalsReported -> {
                    // Those who send the commands follow them.
                }
            }
        }

    private suspend fun ingest(fix: PositionFix): PositionOutcome {
        val current = settings.settings.first()
        val copy = window.contains(fix, current[Defaults.POS_DEDUP_WINDOW_SEC].seconds)
        val valid = PositionNormalizer.normalize(fix, current[Defaults.POS_TIME_SKEW_TOLERANCE_SEC].seconds)
        return when {
            copy -> {
                // The signal meter wants the best path.
                if (window.isCloser(fix)) nodes.update(fix.toNode()).logFailure("node")
                PositionOutcome.DUPLICATE
            }

            valid == null -> {
                PositionOutcome.INVALID
            }

            isAlreadyKnown(valid) -> {
                PositionOutcome.DUPLICATE
            }

            else -> {
                store(valid)
            }
        }
    }

    /**
     * The gateway repeats in each handshake the last position of each node, with its original time. If the
     * clock of the node is wrong, that is not the time with which it was stored, but the place is the same.
     */
    private suspend fun isAlreadyKnown(fix: PositionFix): Boolean {
        if (fix.source != PositionSource.NODEDB) return false
        val last = positions.recent(fix.nodeNum, limit = 1).getOrNull()?.firstOrNull()
        return last?.position == fix.position
    }

    private suspend fun store(fix: PositionFix): PositionOutcome {
        val foreign = attribution.isForeign(fix)
        val write = suspend { positions.ingest(if (foreign) fix else attribution.attribute(fix)) }
        // The second time the subject can be another one: maybe the first one was deleted meanwhile.
        val result = write().let { if (it is AppResult.Err) write() else it }
        result.logFailure("position")
        if (result is AppResult.Ok) window.remember(fix)
        return when {
            result is AppResult.Err -> PositionOutcome.FAILED
            result.getOrNull() == false -> PositionOutcome.DUPLICATE
            foreign -> PositionOutcome.FOREIGN_CHANNEL
            else -> PositionOutcome.STORED
        }
    }

    private suspend fun ingest(report: Telemetry) {
        telemetry.add(report).logFailure("telemetry")
        val news = Node(report.nodeNum, lastHeardAt = report.rxTime, batteryPct = report.batteryPct)
        nodes.update(news).logFailure("node")
    }

    private fun AppResult<*>.logFailure(what: String) {
        if (this is AppResult.Err) logger.log(LogLevel.ERROR, TAG, "Could not store a $what: ${error.code}")
    }

    private companion object {
        const val TAG = "ingestion"
    }
}
