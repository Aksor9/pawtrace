package org.pawtrace.app.tracking

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.World
import org.pawtrace.app.world.Worlds
import org.pawtrace.app.world.statusMonitor
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.tracking.ConnectionPolicy
import org.pawtrace.core.domain.tracking.GapRecorder
import org.pawtrace.core.domain.tracking.TrackingSummary
import org.pawtrace.core.notifications.TrackingNotifications
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Follows the animals of the user as long as the process lives: keeps the connection, starts and stops the
 * service (ADR-005), and writes down what was lost if the last process died. The demo needs none of it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class CollarTracking
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val worlds: Worlds,
        private val settings: SettingsRepository,
        private val clock: Clock,
        private val notifications: TrackingNotifications,
        private val visibility: AppVisibility,
        private val logger: Logger,
        @AppScope private val scope: CoroutineScope,
    ) {
        /**
         * What the user chose. Null in the demo and before choosing, but not while it is being read: a service
         * that Android has just started again has to live until then.
         */
        private val world: Flow<World?> =
            worlds.stage
                .filter { it != Stage.Loading }
                .map { stage -> (stage as? Stage.Inside)?.world?.takeUnless { it.isSimulated } }
                .distinctUntilChanged()

        private val isServiceAllowed = MutableStateFlow(true)
        private var isNewProcess = true

        /** For the notification of the service. */
        val summary: Flow<TrackingSummary> =
            world
                .flatMapLatest { it?.summary() ?: flowOf(TrackingSummary()) }
                .distinctUntilChanged()

        /** Call it once, when the process starts. */
        fun start() {
            scope.launch {
                world.collectLatest { if (it == null) stopService() else track(it) }
            }
        }

        /**
         * Starts the service again after Android closed the app to update it. It can not do it later, because
         * it is only allowed as an answer to that event.
         */
        suspend fun resume() {
            val isNeeded =
                world
                    .first()
                    ?.policy()
                    ?.worksInBackground
                    ?.first() ?: false
            if (isNeeded && !startService(isVisible = false)) onServiceDenied()
        }

        /** Android does not let the app work in the background, so only the user can go on. */
        fun onServiceDenied() {
            logger.log(LogLevel.WARN, TAG, "The service is not allowed to start")
            isServiceAllowed.value = false
            notifications.askToResume()
        }

        fun onServiceStarted() {
            isServiceAllowed.value = true
            notifications.forgetResume()
        }

        private suspend fun track(world: World): Unit =
            coroutineScope {
                if (isNewProcess) {
                    isNewProcess = false
                    launch { world.gapRecorder().run(context.lastExit()) }
                }
                val policy = world.policy()
                launch { policy.run(visibility.isVisible, isServiceAllowed) }
                combine(policy.worksInBackground, visibility.isVisible, ::Pair).collect { (isNeeded, isVisible) ->
                    // On screen it always starts again, because then it can also use the location.
                    if (!isNeeded) {
                        stopService()
                    } else if (isVisible) {
                        startService(isVisible = true)
                    }
                }
            }

        /**
         * With the app on screen, a normal start is enough and the service takes the foreground by itself.
         * [Context.startForegroundService] gives it only some seconds, and a slow phone that is drawing the
         * map can need more: then Android would close the app.
         */
        private fun startService(isVisible: Boolean): Boolean {
            val intent = Intent(context, MeshForegroundService::class.java)
            return try {
                // Without any permission it would fail after starting.
                val canWork = context.serviceTypes(isVisible) != 0
                if (canWork) {
                    if (isVisible) {
                        context.startService(intent)
                    } else {
                        context.startForegroundService(intent)
                    }
                }
                canWork
            } catch (e: IllegalStateException) {
                // The user left the app at the same time, or Android does not allow it.
                logger.log(LogLevel.WARN, TAG, "The service could not start", e)
                false
            }
        }

        private fun stopService() {
            context.stopService(Intent(context, MeshForegroundService::class.java))
        }

        private fun World.policy() =
            with(storage) {
                ConnectionPolicy(
                    gateway,
                    choice,
                    gateways,
                    outings,
                    intervals,
                    settings,
                    DefaultProtocolProfile.value,
                )
            }

        private fun World.gapRecorder() = GapRecorder(storage.outings, storage.nodes, gateway, clock)

        private fun World.summary(): Flow<TrackingSummary> {
            val statuses = storage.statusMonitor(settings, clock).statuses
            return combine(gateway.connectionState, statuses, TrackingSummary::of)
        }

        private companion object {
            const val TAG = "tracking"
        }
    }
