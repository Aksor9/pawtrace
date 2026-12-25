package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.search.FasterCosts
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId

/**
 * Whether the collar of each animal is faster during its outings (RF-ACT-07). It is only a preference: the
 * [IntervalKeeper] follows it, also in the middle of an outing.
 */
public class OutingMode(
    private val subjects: SubjectRepository,
    private val nodes: NodeRepository,
    private val intervals: IntervalKeeper,
    private val costs: FasterCosts,
    private val settings: SettingsRepository,
) {
    /**
     * What the user has to know before turning it on. Fails with [AppError.PublicChannel] if that collar would
     * not keep a short interval.
     */
    public suspend fun costWith(collar: NodeNum?): AppResult<FasterCost> {
        val possible = if (collar == null) AppResult.Ok(Unit) else intervals.check(collar)
        return possible.map { costs.ofOuting(collar) }
    }

    /** The same, with the collar that the animal wears now. */
    public suspend fun costOf(id: SubjectId): AppResult<FasterCost> =
        costWith(
            nodes.assignments
                .first()
                .find { it.isActive && it.subjectId == id }
                ?.nodeNum,
        )

    public suspend fun set(
        id: SubjectId,
        isOn: Boolean,
    ): AppResult<Unit> {
        val subject = subjects.subjects.first().find { it.id == id }
        val own = settings.settings.first().ownOutingMode(isOn)
        return if (subject == null) {
            AppResult.Err(AppError.NotFound("animal"))
        } else {
            subjects.save(subject.copy(overrides = subject.overrides.copy(outingModeEnabled = own)))
        }
    }
}

/** What an animal has to keep for itself. If it wants the same as all of them, nothing. */
public fun AppSettings.ownOutingMode(isOn: Boolean): Boolean? =
    isOn.takeIf { it != get(Defaults.CMD_OUTING_MODE_ENABLED) }
