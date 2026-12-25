package org.pawtrace.app.retention

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.retention.DataRetention
import org.pawtrace.core.domain.retention.OldRecords
import org.pawtrace.core.domain.retention.RecordKind
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class RetentionWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val outings = InMemoryOutingRepository()
    private val asked = mutableListOf<RecordKind>()
    private val records =
        object : OldRecords {
            override suspend fun deleteSome(
                kind: RecordKind,
                before: Instant,
            ): AppResult<Int> {
                asked += kind
                return AppResult.Ok(0)
            }
        }
    private val retention = DataRetention(records, outings, InMemorySettingsRepository(), FakeClock(Samples.START))
    private val factory = RetentionWorker.Factory { retention }

    @Before
    fun setUp() =
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setWorkerFactory(factory).build(),
        )

    private suspend fun work() =
        TestListenableWorkerBuilder<RetentionWorker>(context).setWorkerFactory(factory).build().doWork()

    @Test
    fun `it deletes what is old, or tries again after the outing`() =
        runTest {
            outings.start(Outing(OutingId("walk"), "Walk", Samples.START))
            assertEquals(ListenableWorker.Result.retry(), work())
            assertEquals(emptyList(), asked.toList())
            outings.finish(OutingId("walk"), Samples.START)
            assertEquals(ListenableWorker.Result.success(), work())
            assertEquals(RecordKind.entries.toList(), asked.toList())
        }

    @Test
    fun `Android is asked once for a moment each day`() =
        runBlocking {
            suspend fun scheduled(): WorkInfo =
                WorkManager
                    .getInstance(context)
                    .getWorkInfosForUniqueWorkFlow(RetentionSchedule.NAME)
                    .first()
                    .single()
            RetentionSchedule(context).start()
            val first = scheduled()
            assertEquals(1.days, first.periodicityInfo?.repeatIntervalMillis?.milliseconds)
            RetentionSchedule(context).start()
            assertEquals(first.id, scheduled().id)
        }
}
