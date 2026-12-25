package org.pawtrace.core.domain.interval

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.freshness.EffectiveIntervalResolver
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val ORDERS = setOf(CommandType.READ_INTERVALS, CommandType.CHANGE_INTERVALS)

/**
 * Makes the collars faster when they have to be, and always gives them back their own intervals (SDD §9.8).
 *
 * There must be only one for each gateway.
 */
public class IntervalKeeper(
    private val inputs: IntervalInputs,
    private val intervals: IntervalRepository,
    private val scheduler: CommandScheduler,
    private val commands: CommandRepository,
    private val gateway: MeshGateway,
    private val clock: Clock,
) {
    /** Held while a state changes, because the user, the collar and the time change it. */
    private val changing = Mutex()

    /** Fails with [AppError.PublicChannel] if a collar would not keep a short interval. */
    public suspend fun check(node: NodeNum): AppResult<Unit> {
        val info = (gateway.connectionState.value as? ConnectionState.Ready)?.gateway
        val isPublic = info?.hears(inputs.scenes.first(), node) == false
        return if (isPublic) AppResult.Err(AppError.PublicChannel) else DONE
    }

    /**
     * Makes a collar fast for `cmd.searchMode.maxDurationMin`, from now also if it already was. It fails if
     * [check] does.
     */
    public suspend fun startSearch(node: NodeNum): AppResult<Unit> {
        val possible = check(node)
        if (possible is AppResult.Err) return possible
        val current =
            inputs.scenes
                .first()
                .settings
        return changing.withLock {
            val now = clock.now()
            val until = now + current[Defaults.CMD_SEARCH_MODE_MAX_DURATION_MIN].minutes
            val goal = IntervalGoal(IntervalProfile.SEARCH, current.searchIntervals, until)
            when (val before = intervals.find(node)) {
                is AppResult.Ok -> before.value.towards(goal, node, now)?.let { intervals.save(it) } ?: DONE
                is AppResult.Err -> before
            }
        }
    }

    /** Because the animal was found, or because the user does not want it any more. Then it is restored. */
    public suspend fun stopSearch(node: NodeNum): AppResult<Unit> =
        changing.withLock {
            when (val before = intervals.find(node)) {
                is AppResult.Ok -> before.value?.let { intervals.save(it.copy(expiresAt = clock.now())) } ?: DONE
                is AppResult.Err -> before
            }
        }

    /** Works while it is not cancelled. What was left from before also counts. */
    public suspend fun run(): Unit =
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) {
                gateway.events.filterIsInstance<MeshEvent.IntervalsReported>().collect(::note)
            }
            val info = gateway.connectionState.map { (it as? ConnectionState.Ready)?.gateway }.distinctUntilChanged()
            val orders = commands.unfinished.map { all -> all.filter { it.type in ORDERS } }.distinctUntilChanged()
            combine(inputs.scenes, intervals.states, info, orders) { scene, states, gateway, _ ->
                Situation(scene, states.map { it.node }.toSet() + scene.onOuting, gateway)
            }.collectLatest { it.work() }
        }

    private suspend fun note(report: MeshEvent.IntervalsReported) {
        val agreed = inputs.agreedFor(report.node)
        changing.withLock {
            val before = intervals.find(report.node).getOrNull() ?: return
            val after = before.reported(report.intervals, report.hasSmartBroadcast, clock.now(), agreed)
            if (after != before) intervals.save(after)
        }
    }

    private suspend fun Situation.work() {
        while (true) {
            // An order is written before it is sent, and both have to happen.
            val moments = withContext(NonCancellable) { collars.mapNotNull { attend(it) } }
            val lookAgainAt = moments.minOrNull() ?: return
            delay((lookAgainAt - clock.now()).coerceAtLeast(Duration.ZERO))
        }
    }

    /** When something can change without anything new. */
    private suspend fun Situation.attend(collar: NodeNum): Instant? =
        changing.withLock {
            val now = clock.now()
            val before = (intervals.find(collar) as? AppResult.Ok ?: return null).value
            val wanted = before.towards(scene.goalOf(collar, before, now), collar, now)
            if (wanted == null) {
                if (before != null) intervals.forget(collar)
                return null
            }
            val state = wanted.after(observedPace(wanted), now)
            val plan = state.plan(conditions(state), now)
            val isStored = plan.state == before || intervals.save(plan.state) is AppResult.Ok
            if (isStored && plan.order != null) scheduler.submit(collar, plan.order, state.priority)
            plan.lookAgainAt
        }

    private suspend fun Situation.conditions(state: IntervalState): IntervalConditions {
        val orders = commands.latest(state.node).first().filter { it.type in ORDERS }
        return IntervalConditions(
            isConnected = info != null,
            hasPrivateChannel = info != null && info.hears(scene, state.node),
            isBusy = orders.any { !it.isFinished },
            isRefused = orders.any { it.isRefusal && it.queuedAt >= state.requestedAt },
            lastHeardAt = scene.lastHeardAt(state.node),
            retry = scene.settings[Defaults.CMD_INTERVAL_RESTORE_RETRY_SEC].seconds,
            maxRetries = scene.settings[Defaults.CMD_INTERVAL_RESTORE_MAX_RETRIES],
        )
    }

    private fun IntervalState.after(
        observed: Duration?,
        now: Instant,
    ) = when {
        isProvedBy(observed) -> confirmed(now)
        isDeniedBy(observed) -> doubted(now)
        else -> this
    }

    private fun Situation.observedPace(state: IntervalState): Duration? {
        val since = state.confirmedAt ?: state.requestedAt
        val recent = scene.animalWith(state.node)?.recent.orEmpty()
        return EffectiveIntervalResolver.observed(recent.filter { it.rxTime >= since }, scene.settings)
    }

    private val CommandRecord.isRefusal: Boolean get() = errorCode == AppError.NotAuthorized.code

    /** Without a key of its own, it would go back to be slow by itself. */
    private fun GatewayInfo.hears(
        scene: IntervalScene,
        collar: NodeNum,
    ): Boolean = scene.channelOf(collar) !in publicChannels

    /** Someone waits for a search. For the rest there is time. */
    private val IntervalState.priority: CommandPriority
        get() = if (profile == IntervalProfile.SEARCH) CommandPriority.SEARCH else CommandPriority.CONFIGURATION

    private class Situation(
        val scene: IntervalScene,
        val collars: Set<NodeNum>,
        val info: GatewayInfo?,
    )

    private companion object {
        val DONE = AppResult.Ok(Unit)
    }
}
