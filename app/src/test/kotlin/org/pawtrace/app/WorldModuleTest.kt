package org.pawtrace.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class WorldModuleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = InMemorySettingsRepository()
    private val clock = SystemClock()

    @Test
    fun `the domain reads the database of the app`() =
        runTest {
            val storage = WorldModule.storage(context, DefaultDispatcherProvider())
            val monitor = WorldModule.statusMonitor(storage, settings, clock)
            assertEquals(emptyList(), monitor.statuses.first())
            storage.subjects.saveSpecies(Samples.DOG)
            storage.subjects.save(Samples.subject("Luna"))
            assertEquals(listOf("Luna"), monitor.statuses.first().map { it.subject.name })
            assertEquals(
                1,
                WorldModule
                    .tracks(storage, settings, clock)
                    .tracks
                    .first()
                    .size,
            )
        }
}
