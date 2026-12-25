package org.pawtrace.core.domain.retention

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import kotlin.test.assertEquals

class FullDeletionTest {
    private val intervals = InMemoryIntervalRepository()
    private var result: AppResult<Unit> = AppResult.Ok(Unit)
    private val deletion = FullDeletion(intervals) { result }

    private suspend fun collar(
        number: Long,
        profile: IntervalProfile,
        status: IntervalStatus,
    ) = intervals.save(
        IntervalState(NodeNum(number), profile, TrackerIntervals(60, 30), requestedAt = Samples.START, status),
    )

    @Test
    fun `it counts the collars that nobody would slow down`() =
        runTest {
            assertEquals(0, deletion.fastCollars.first())
            collar(1, IntervalProfile.NORMAL, IntervalStatus.CONFIRMED)
            assertEquals(0, deletion.fastCollars.first())
            collar(2, IntervalProfile.SEARCH, IntervalStatus.CONFIRMED)
            collar(3, IntervalProfile.NORMAL, IntervalStatus.RESTORING)
            collar(4, IntervalProfile.NORMAL, IntervalStatus.DESYNCED)
            assertEquals(3, deletion.fastCollars.first())
        }

    @Test
    fun `it says if the phone could not delete the data`() =
        runTest {
            assertEquals(AppResult.Ok(Unit), deletion.run())
            result = AppResult.Err(AppError.Storage("erase"))
            assertEquals(result, deletion.run())
        }
}
