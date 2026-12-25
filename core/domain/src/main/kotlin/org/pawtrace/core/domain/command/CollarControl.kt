package org.pawtrace.core.domain.command

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What the user can ask a collar now, and what happened with the last time. */
public data class CollarControls(
    public val collar: NodeNum,
    /** The last time that the app asked for its position. */
    public val position: CommandReport? = null,
    public val ring: CommandReport? = null,
    /** Until then the collar ignores who asks where it is, because it has just said it. */
    public val restsUntil: Instant? = null,
    /** With a model that the app does not know, nobody can promise a sound. */
    public val hasBuzzer: Boolean = false,
)

/** Asks things to the collars, and says what is possible with each model (RF-ACT-01, RF-ACT-02). */
public class CollarControl(
    private val scheduler: CommandScheduler,
    private val commands: CommandRepository,
    private val nodes: NodeRepository,
    private val hardware: HardwareRegistry,
    private val clock: Clock,
) {
    /** The one that the animal wears now, or `null`. */
    public fun collarOf(id: SubjectId): Flow<NodeNum?> =
        nodes.assignments
            .map { worn -> worn.find { it.isActive && it.subjectId == id }?.nodeNum }
            .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    public fun controls(node: NodeNum): Flow<CollarControls> =
        combine(
            capabilities(node),
            commands.latest(node),
            scheduler.waits,
            commands.lastAnswerAt(node, CommandType.REQUEST_POSITION),
        ) { model, latest, waits, answeredAt ->
            val reports = latest.associate { it.type to CommandReport(it, waits[it.id].takeIf { _ -> it.isQueued }) }
            CollarControls(
                collar = node,
                position = reports[CommandType.REQUEST_POSITION],
                ring = reports[CommandType.RING],
                restsUntil = model.restsUntil(answeredAt),
                hasBuzzer = model.hasBuzzer,
            )
        }.transformLatest { controls ->
            val rest = controls.restsUntil?.minus(clock.now())
            if (rest != null && rest.isPositive()) {
                emit(controls)
                delay(rest)
            }
            emit(controls.copy(restsUntil = null))
        }.distinctUntilChanged()

    /** Fails with [AppError.CollarResting] if the collar would not listen. */
    public suspend fun requestPosition(
        node: NodeNum,
        priority: CommandPriority = CommandPriority.USER,
    ): AppResult<Unit> {
        val answeredAt = commands.lastAnswerAt(node, CommandType.REQUEST_POSITION).first()
        val rest = capabilities(node).first().restsUntil(answeredAt)
        return if (rest != null && clock.now() < rest) {
            AppResult.Err(AppError.CollarResting)
        } else {
            scheduler.submit(node, CommandType.REQUEST_POSITION, priority).map { }
        }
    }

    public suspend fun ring(node: NodeNum): AppResult<Unit> = scheduler.submit(node, CommandType.RING).map { }

    private fun capabilities(node: NodeNum): Flow<HardwareCapabilities> =
        nodes.nodes
            .map { all -> all.find { it.num == node }?.hwModel }
            .distinctUntilChanged()
            .map { hardware.capabilitiesOf(it).getOrNull() ?: HardwareCapabilities.CONSERVATIVE }

    private fun HardwareCapabilities.restsUntil(answeredAt: Instant?): Instant? =
        minPositionReplySec?.let { answeredAt?.plus(it.seconds) }
}
