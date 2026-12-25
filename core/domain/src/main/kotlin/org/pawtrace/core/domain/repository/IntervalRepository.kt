package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.model.NodeNum

/**
 * The collars whose interval the app has changed. It survives the death of the app, because someone has to
 * give them back their own one (SDD §9.8).
 */
public interface IntervalRepository {
    /** In the order of the numbers of the collars. */
    public val states: Flow<List<IntervalState>>

    public suspend fun find(node: NodeNum): AppResult<IntervalState?>

    /** Creates the state of that collar or replaces it. */
    public suspend fun save(state: IntervalState): AppResult<Unit>

    /** Does nothing if there is none. */
    public suspend fun forget(node: NodeNum): AppResult<Unit>
}
