package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Starts and ends outings (RF-SAL-01). The service, the connection and the alerts follow the active one. */
public class OutingKeeper(
    private val outings: OutingRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * It can include the last minutes, but not those of the previous outing. Fails with
     * [AppError.OutingInProgress] if there is an active one (REV-09).
     *
     * @param previousMin how many minutes. `null` follows the settings.
     */
    @OptIn(ExperimentalUuidApi::class)
    public suspend fun start(
        name: String,
        subjects: Set<SubjectId>,
        previousMin: Int? = null,
    ): AppResult<Outing> {
        if (name.isBlank()) return AppResult.Err(AppError.InvalidInput("outing name"))
        val now = clock.now()
        val wanted = now - (previousMin ?: settings.settings.first()[Defaults.OUTING_INCLUDE_PREVIOUS_MIN]).minutes
        val ends = outings.outings.first().mapNotNull { it.endedAt }
        val startedAt = (ends.filter { it <= now } + wanted).max()
        val outing = Outing(OutingId(Uuid.random().toString()), name.trim(), startedAt, subjects = subjects)
        return outings.start(outing).map { outing }
    }

    /** Fails with [AppError.NotFound] if it had already ended. */
    public suspend fun finish(outing: Outing): AppResult<Unit> =
        // The clock of the phone can go back.
        outings.finish(outing.id, maxOf(clock.now(), outing.startedAt))
}
