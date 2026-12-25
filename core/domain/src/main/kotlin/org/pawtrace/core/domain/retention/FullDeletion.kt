package org.pawtrace.core.domain.retention

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.IntervalRepository

/** All that the app keeps in the phone: data, settings, keys, photos and maps. */
public fun interface StoredData {
    /** If it goes well the app ends, so nobody may see the result. */
    public suspend fun eraseAll(): AppResult<Unit>
}

/** Leaves the app as if it had just been installed (SDD §15.3). */
public class FullDeletion(
    intervals: IntervalRepository,
    private val data: StoredData,
) {
    /**
     * How many collars can still be faster than usual because of this app. Without its data, it could not give
     * them back their own intervals (SDD §9.8).
     */
    public val fastCollars: Flow<Int> =
        intervals.states.map { states -> states.count { !it.isRestored } }.distinctUntilChanged()

    public suspend fun run(): AppResult<Unit> = data.eraseAll()
}
