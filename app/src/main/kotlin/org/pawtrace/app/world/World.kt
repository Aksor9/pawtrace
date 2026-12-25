package org.pawtrace.app.world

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
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.tracking.ConnectionChoice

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
    val scheduler: CommandScheduler,
    val isSimulated: Boolean,
) {
    val choice = ConnectionChoice()
}

/** What the user can ask the collars of this world. */
internal fun World.collars(
    hardware: HardwareRegistry,
    clock: Clock,
): CollarControl = CollarControl(scheduler, storage.commands, storage.nodes, hardware, clock)

/** Sends the commands of the user to the collars. It has to be the same one while the gateway is. */
internal fun PawTraceStorage.scheduler(
    gateway: MeshGateway,
    settings: SettingsRepository,
    clock: Clock,
    logger: Logger,
): CommandScheduler = CommandScheduler(gateway, commands, settings, clock, logger)

/** Stores everything that the mesh brings (ADR-004). */
internal fun PawTraceStorage.pipeline(
    settings: SettingsRepository,
    logger: Logger,
): IngestionPipeline =
    IngestionPipeline(
        positions,
        nodes,
        telemetry,
        PositionAttribution(nodes, outings, groupChannel = { null }),
        settings,
        logger,
    )

/** Nobody is looking when a world is created, so what fails is only written. */
internal fun <T> AppResult<T>.logFailure(logger: Logger): AppResult<T> =
    also { if (it is AppResult.Err) logger.log(LogLevel.ERROR, "world", "Could not start: ${it.error.code}") }
