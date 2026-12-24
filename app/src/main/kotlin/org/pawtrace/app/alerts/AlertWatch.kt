package org.pawtrace.app.alerts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pawtrace.app.AppScope
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.World
import org.pawtrace.app.world.Worlds
import org.pawtrace.app.world.logFailure
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.alert.AlertInputs
import org.pawtrace.core.domain.alert.AlertMonitor
import org.pawtrace.core.domain.alert.addMissingRules
import org.pawtrace.core.domain.device.BatterySaver
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.UserLocator
import javax.inject.Inject
import javax.inject.Singleton

/** Watches the animals of the user, or those of the demo, as long as the process lives. */
@Singleton
class AlertWatch
    @Inject
    constructor(
        private val worlds: Worlds,
        private val notifier: Notifier,
        private val saver: BatterySaver,
        private val settings: SettingsRepository,
        private val clock: Clock,
        private val logger: Logger,
        @param:AppScope private val scope: CoroutineScope,
    ) {
        /** Call it once, when the process starts. */
        fun start() {
            scope.launch {
                worlds.stage.collectLatest { if (it is Stage.Inside) watch(it.world) }
            }
        }

        private suspend fun watch(world: World) {
            world.storage.alerts
                .addMissingRules()
                .logFailure(logger)
            val inputs =
                with(world) {
                    val animals = with(storage) { AnimalRecords(subjects, nodes, positions, settings) }
                    val locator = UserLocator(locations, gateway, storage.positions, saver, settings, clock)
                    AlertInputs(animals, storage.outings, gateway, locator, settings, clock)
                }
            try {
                AlertMonitor(inputs, world.storage.alerts, notifier, logger).run()
            } finally {
                // The animals of the demo do not exist, so nobody has to look for them after it.
                if (world.isSimulated) withContext(NonCancellable) { world.storage.alerts.forgetActive() }
            }
        }

        private suspend fun AlertRepository.forgetActive() = active.first().forEach { notifier.cancel(it.id) }
    }
