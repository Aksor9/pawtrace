package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.TrackingGap
import kotlin.time.Instant

/** Outings, finished and active. */
public interface OutingRepository {
    /** The active outing, which survives the death of the process (RF-SAL-05). */
    public val active: Flow<Outing?>

    /** All of them, newest first. */
    public val outings: Flow<List<Outing>>

    /**
     * Stores a new active outing. The positions that its subjects already have since it started are part of
     * it, unless they belong to another one. Fails with [AppError.OutingInProgress] if there is an active one
     * (REV-09), and with [AppError.NotFound] if one of its subjects does not exist.
     */
    public suspend fun start(outing: Outing): AppResult<Unit>

    /** From now on the user carries this gateway. Fails with [AppError.NotFound] if the outing is not active. */
    public suspend fun useGateway(
        id: OutingId,
        gateway: GatewayId,
    ): AppResult<Unit>

    /** Fails with [AppError.NotFound] if that outing is not the active one. */
    public suspend fun finish(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit>

    /**
     * Changes the name, the notes and what the user leaves out (RF-EST-10), and nothing else. Fails with
     * [AppError.NotFound] if the outing does not exist.
     */
    public suspend fun edit(outing: Outing): AppResult<Unit>

    /** Deletes the outing with its positions and alerts. */
    public suspend fun delete(id: OutingId): AppResult<Unit>

    /** When the app was not running, oldest first. */
    public fun gaps(id: OutingId): Flow<List<TrackingGap>>

    /** If a gap is already open it goes on, because the app never got to work in between. */
    public suspend fun openGap(
        id: OutingId,
        from: Instant,
    ): AppResult<Unit>

    /** Does nothing if there is no gap. [finish] does it too. */
    public suspend fun closeGap(
        id: OutingId,
        at: Instant,
    ): AppResult<Unit>
}
