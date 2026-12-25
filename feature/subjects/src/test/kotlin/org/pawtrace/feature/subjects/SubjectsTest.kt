package org.pawtrace.feature.subjects

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.subjects.list.SubjectsLinks
import org.pawtrace.feature.subjects.list.SubjectsRoute
import org.pawtrace.feature.subjects.list.SubjectsViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class SubjectsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val subjects = InMemorySubjectRepository()
    private val opened = mutableListOf<SubjectId?>()
    private val places = mutableListOf<String>()

    private fun open() {
        val nodes = InMemoryNodeRepository()
        val settings = InMemorySettingsRepository()
        val monitor =
            SubjectStatusMonitor(
                AnimalRecords(
                    subjects,
                    nodes,
                    InMemoryPositionRepository(nodes),
                    InMemoryIntervalRepository(),
                    settings,
                ),
                InMemoryAlertRepository(),
                settings,
                FakeClock(),
            )
        val viewModel = SubjectsViewModel(monitor, subjects)
        val links =
            SubjectsLinks(opened::add, { places += "nodes" }, { places += "groups" }, { places += "archive" })
        compose.setContent {
            PawTraceTheme { SubjectsRoute(links, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    @Test
    fun `without animals it invites to add the first one`() {
        open()
        compose.onNodeWithText(context.getString(R.string.subjects_none)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.add)).performClick()
        assertEquals(listOf<SubjectId?>(null), opened)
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

    @Test
    fun `the menu leads to the nodes, the groups and the archive`() {
        open()
        listOf(R.string.nodes, R.string.groups, R.string.archive_list).forEach {
            compose.onNodeWithContentDescription(context.getString(R.string.options)).performClick()
            click(context.getString(it))
        }
        assertEquals(listOf("nodes", "groups", "archive"), places)
    }

    /** RF-ANI-04. */
    @Test
    fun `a group filters the list until it is touched again`() {
        runBlocking {
            subjects.saveSpecies(Animals.dog)
            listOf(Animals.nala, Animals.bimba).forEach { subjects.save(it) }
            subjects.saveGroup(SubjectGroup(GroupId("pack"), "Pack", setOf(Animals.nala.id)))
            subjects.saveGroup(SubjectGroup(GroupId("empty"), "Herd"))
        }
        open()
        click("Pack")
        compose.onNodeWithText("Nala").assertIsDisplayed()
        compose.onNodeWithText("Bimba").assertDoesNotExist()
        click("Herd")
        compose.onNodeWithText(context.getString(R.string.group_empty)).assertIsDisplayed()
        click("Herd")
        compose.onNodeWithText("Bimba").assertIsDisplayed()
    }

    /** RF-ANI-05. */
    @Test
    fun `an archived animal is not in the list`() {
        runBlocking {
            subjects.saveSpecies(Animals.dog)
            subjects.save(Animals.nala.copy(archived = true))
        }
        open()
        compose.onNodeWithText("Nala").assertDoesNotExist()
    }
}
