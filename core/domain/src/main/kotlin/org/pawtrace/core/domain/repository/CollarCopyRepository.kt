package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.model.NodeNum

/** One copy of each collar that the app has set up (RF-PRV-06). */
public interface CollarCopyRepository {
    /** The newest first. */
    public val copies: Flow<List<CollarCopy>>

    /** Replaces the one of that collar, unless it is newer. */
    public suspend fun save(copy: CollarCopy): AppResult<Unit>

    /** Does nothing if there is none of that collar. */
    public suspend fun update(
        node: NodeNum,
        change: (CollarCopy) -> CollarCopy,
    ): AppResult<Unit>
}
