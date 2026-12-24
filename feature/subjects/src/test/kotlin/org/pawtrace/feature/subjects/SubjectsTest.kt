package org.pawtrace.feature.subjects

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.subjects.list.SubjectsRoute
import org.pawtrace.feature.subjects.list.SubjectsViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class SubjectsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val subjects = InMemorySubjectRepository()
    private val opened = mutableListOf<SubjectId?>()
    private var hasOpenedNodes = false

    private fun open() {
        val nodes = InMemoryNodeRepository()
        val monitor =
            SubjectStatusMonitor(
                subjects,
                nodes,
                InMemoryPositionRepository(nodes),
                InMemoryAlertRepository(),
                InMemorySettingsRepository(),
                FakeClock(),
            )
        val viewModel = SubjectsViewModel(monitor)
        compose.setContent {
            PawTraceTheme { SubjectsRoute(opened::add, { hasOpenedNodes = true }, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    @Test
    fun `without animals it invites to add the first one`() {
        open()
        compose.onNodeWithText(context.getString(R.string.subjects_none)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.add)).performClick()
        assertEquals(listOf<SubjectId?>(null), opened)
        compose.onNodeWithText(context.getString(R.string.nodes)).performClick()
        assertTrue(hasOpenedNodes)
    }

    @Test
    fun `touching an animal opens it`() {
        runBlocking {
            subjects.saveSpecies(Animals.dog)
            subjects.save(Animals.nala)
        }
        open()
        compose.onNodeWithText("Nala").performClick()
        assertEquals(listOf<SubjectId?>(Animals.nala.id), opened)
    }
}
