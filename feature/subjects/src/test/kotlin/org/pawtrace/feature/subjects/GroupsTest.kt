package org.pawtrace.feature.subjects

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.subjects.archive.ArchiveRoute
import org.pawtrace.feature.subjects.archive.ArchiveViewModel
import org.pawtrace.feature.subjects.groups.GroupsRoute
import org.pawtrace.feature.subjects.groups.GroupsViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The groups and the archive. The screen is narrow for the same reason as in [EditSubjectTest]. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class GroupsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val subjects = InMemorySubjectRepository()
    private val old = Animals.kira.copy(archived = true)
    private val pack = SubjectGroup(GroupId("pack"), "Pack", setOf(Animals.nala.id, old.id))

    private fun text(
        @StringRes id: Int,
    ) = context.getString(id)

    private fun fill(vararg groups: SubjectGroup) =
        runBlocking {
            subjects.saveSpecies(Animals.dog)
            listOf(Animals.nala, Animals.bimba, old).forEach { subjects.save(it) }
            groups.forEach { subjects.saveGroup(it) }
        }

    private fun open(repository: SubjectRepository = subjects) {
        val viewModel = GroupsViewModel(repository)
        compose.setContent { PawTraceTheme { GroupsRoute({}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun clickInDialog(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun stored(): List<SubjectGroup> = runBlocking { subjects.groups.first() }

    @Test
    fun `a group needs a name, and can have any of the animals`() {
        fill()
        open()
        compose.onNodeWithText(text(R.string.groups_none)).assertIsDisplayed()
        click(text(R.string.groups_add))
        compose.onNodeWithText(text(R.string.subjects_save)).assertIsNotEnabled()
        compose.onNodeWithText("Kira").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement(" Herd ")
        clickInDialog("Nala")
        clickInDialog("Bimba")
        clickInDialog("Nala")
        clickInDialog(text(R.string.subjects_save))
        assertEquals("Herd" to setOf(Animals.bimba.id), stored().single().let { it.name to it.members })
        compose.onNodeWithText("Bimba", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `changing a group keeps its archived animals`() {
        fill(pack)
        open()
        click("Pack")
        clickInDialog("Bimba")
        clickInDialog(text(R.string.subjects_save))
        assertEquals(listOf(pack.copy(members = pack.members + Animals.bimba.id)), stored())
    }

    @Test
    fun `deleting a group keeps its animals, and can be tried again`() {
        fill(pack)
        val problem = AppError.Storage("full")
        var isFull = true
        val fragile =
            object : SubjectRepository by subjects {
                override suspend fun deleteGroup(id: GroupId) =
                    if (isFull) AppResult.Err(problem) else this@GroupsTest.subjects.deleteGroup(id)
            }
        open(fragile)
        click("Pack")
        clickInDialog(text(R.string.groups_delete))
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        assertEquals(listOf(pack), stored())
        isFull = false
        click(text(problem.suggestedAction.label))
        assertEquals(emptyList(), stored())
        assertEquals(3, runBlocking { subjects.subjects.first() }.size)
    }

    @Test
    fun `the archive has only the archived animals, and opens them`() {
        fill()
        val opened = mutableListOf<SubjectId>()
        val viewModel = ArchiveViewModel(subjects)
        compose.setContent { PawTraceTheme { ArchiveRoute(opened::add, onBack = {}, viewModel = viewModel) } }
        compose.onNodeWithText("Nala").assertDoesNotExist()
        click("Kira")
        assertEquals(listOf(old.id), opened)
    }
}
