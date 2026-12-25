package org.pawtrace.app.alerts

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.World
import org.pawtrace.app.world.Worlds
import org.pawtrace.app.world.collars
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.SubjectId
import javax.inject.Inject

/** What the user answers to an alert from outside the app. Android can have closed it in the meantime. */
class AlertActions
    @Inject
    constructor(
        private val worlds: Worlds,
        private val notifier: Notifier,
        private val hardware: HardwareRegistry,
        private val clock: Clock,
    ) {
        /** `null` before choosing which animals to see. */
        private val world: Flow<World?> =
            worlds.stage
                .filter { it != Stage.Loading }
                .map { (it as? Stage.Inside)?.world }

        private val alerts: Flow<AlertRepository?> = world.map { it?.storage?.alerts }

        /** An alert that is not there any more has nothing to acknowledge, so its failure says nothing. */
        suspend fun acknowledge(id: AlertEventId) {
            alerts.first()?.acknowledge(id, clock.now())
            notifier.cancel(id)
        }

        /** Before any other command, because the animal can be in trouble. */
        suspend fun requestPosition(id: SubjectId): AppResult<Unit> {
            val collars = world.first()?.collars(hardware, clock)
            val collar = collars?.collarOf(id)?.first()
            return if (collar == null) {
                AppResult.Err(AppError.NotFound("collar"))
            } else {
                collars.requestPosition(collar, CommandPriority.SEARCH)
            }
        }

        /** Whether the alert goes on and nobody has answered. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun isPending(id: AlertEventId): Flow<Boolean> =
            alerts
                .flatMapLatest { it?.active ?: flowOf(emptyList()) }
                .map { active -> active.any { it.id == id && it.acknowledgedAt == null } }
                .distinctUntilChanged()
    }
