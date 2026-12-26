package org.pawtrace.app.world

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.ingestion.GroupChannel
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.interval.IntervalInputs
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.CopyKeeper
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.search.SearchMode
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor

/**
 * Where the animals live: their storage, the mesh that brings their positions and the place of the user.
 *
 * There is one for the real animals and another one for each demo, so that what is simulated never mixes
 * with what is real (RF-SIM-03). The screens do not know in which one they are.
 */
class World(
    /** The same after the death of the process, because the saved state of the screens belongs to it. */
    val id: String,
    val storage: PawTraceStorage,
    val gateway: MeshGateway,
    val locations: LocationSource,
    val headings: HeadingSource,
    val capture: TrafficCapture,
    val orders: CollarOrders,
    /** The private channel of its nodes, and the PIN of each one. */
    val secrets: NodeSecrets,
    val isSimulated: Boolean,
) {
    val choice = ConnectionChoice()
}

/** What the user can ask the collars of this world. */
internal fun World.collars(
    hardware: HardwareRegistry,
    clock: Clock,
): CollarControl = CollarControl(orders.scheduler, storage.commands, storage.nodes, hardware, clock)

internal fun World.searchMode(settings: SettingsRepository): SearchMode =
    SearchMode(storage.animals(settings), orders.intervals)

/** Those who talk to the collars. They have to be the same ones while the gateway is. */
class CollarOrders(
    val scheduler: CommandScheduler,
    val intervals: IntervalKeeper,
) {
    /** Works while it is not cancelled. */
    suspend fun run(): Unit =
        coroutineScope {
            launch { scheduler.run() }
            launch { intervals.run() }
        }
}

internal fun PawTraceStorage.orders(
    gateway: MeshGateway,
    settings: SettingsRepository,
    clock: Clock,
    logger: Logger,
    pins: NodePins,
): CollarOrders {
    val profile = DefaultProtocolProfile.value
    val scheduler = CommandScheduler(gateway, commands, intervals, settings, clock, logger, profile, pins)
    val inputs = IntervalInputs(animals(settings), nodes, outings, settings)
    return CollarOrders(scheduler, IntervalKeeper(inputs, intervals, scheduler, commands, gateway, clock))
}

internal fun PawTraceStorage.animals(settings: SettingsRepository): AnimalRecords =
    AnimalRecords(subjects, nodes, positions, intervals, settings)

internal fun PawTraceStorage.statusMonitor(
    settings: SettingsRepository,
    clock: Clock,
): SubjectStatusMonitor = SubjectStatusMonitor(animals(settings), alerts, settings, clock)

/** Stores everything that the mesh brings (ADR-004). */
internal fun PawTraceStorage.pipeline(
    groupChannel: GroupChannel,
    settings: SettingsRepository,
    logger: Logger,
): IngestionPipeline =
    IngestionPipeline(
        positions,
        nodes,
        telemetry,
        PositionAttribution(nodes, outings, groupChannel),
        settings,
        logger,
    )

/** Only for those of the collars that somebody has set up with the app. */
internal fun PawTraceStorage.copyKeeper(
    clock: Clock,
    logger: Logger,
): CopyKeeper = CopyKeeper(collarCopies, clock, logger)

/** Nobody is looking when a world is created, so what fails is only written. */
internal fun <T> AppResult<T>.logFailure(logger: Logger): AppResult<T> =
    also { if (it is AppResult.Err) logger.log(LogLevel.ERROR, "world", "Could not start: ${it.error.code}") }
