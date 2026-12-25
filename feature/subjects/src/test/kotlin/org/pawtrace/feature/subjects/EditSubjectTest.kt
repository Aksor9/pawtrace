package org.pawtrace.feature.subjects

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.SubjectColorCheck
import org.pawtrace.core.designsystem.theme.SubjectPalette
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.subject.SubjectEditor
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPhotoStore
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.SearchBench
import org.pawtrace.feature.subjects.edit.AnimalToEdit
import org.pawtrace.feature.subjects.edit.EditSubjectForm
import org.pawtrace.feature.subjects.edit.EditSubjectUiEvent
import org.pawtrace.feature.subjects.edit.EditSubjectViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

/**
 * The whole form, with its dialogs.
 *
 * In a wider screen, the windows of Robolectric ignore the width that a dialog with a text field asks for,
 * and measure it again for ever.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class EditSubjectTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val picture = "content://gallery/1"
    private val repository = InMemorySubjectRepository()
    private val photos = InMemoryPhotoStore(picture)
    private val nodes = InMemoryNodeRepository()
    private val clock = FakeClock()
    private val editor = SubjectEditor(repository, photos, nodes, clock)
    private val positions = InMemoryPositionRepository(nodes)
    private val mesh = FakeMeshGateway()
    private val directory = NodeDirectory(nodes, repository, positions, mesh)
    private val settings = InMemorySettingsRepository()
    private val outingMode = SearchBench(repository, nodes, positions, mesh, settings, clock).outingMode
    private val saved = SavedStateHandle()
    private lateinit var viewModel: EditSubjectViewModel
    private var isClosed = false
    private var hasOpenedSpecies = false

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    private fun meters(value: Int) = text(DesignR.string.quantity, "$value", "m")

    private fun newViewModel(
        id: String?,
        collar: NodeNum? = null,
    ) = EditSubjectViewModel(
        AnimalToEdit(id?.let(::SubjectId), collar),
        saved,
        repository,
        editor,
        outingMode,
        directory,
        settings,
    )

    /** @param edited one of [existing], or a new one if there is none. */
    private fun open(
        vararg existing: Subject,
        edited: Subject? = null,
        collar: NodeNum? = null,
    ) {
        runBlocking {
            listOf(Animals.dog, Animals.horse).forEach { repository.saveSpecies(it) }
            existing.forEach { repository.save(it) }
        }
        viewModel = newViewModel(edited?.id?.value, collar)
        compose.setContent {
            PawTraceTheme {
                EditSubjectForm(
                    viewModel,
                    onClose = { isClosed = true },
                    onEditSpecies = { hasOpenedSpecies = true },
                    onPickPhoto = { viewModel.onEvent(EditSubjectUiEvent.PhotoPicked(picture)) },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun clickInDialog(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun write(
        @StringRes field: Int,
        value: String,
    ) {
        val node = compose.onNode(hasSetTextAction() and hasText(text(field)))
        node.performScrollTo()
        node.performTextClearance()
        node.performTextInput(value)
        compose.waitForIdle()
    }

    private fun save() {
        compose.onNodeWithText(text(R.string.subjects_save)).performClick()
        compose.waitForIdle()
    }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun stored(): List<Subject> = runBlocking { repository.subjects.first() }

    @Test
    fun `a new animal needs a name and a species, and the form says so`() {
        open()
        compose.onNodeWithText(text(R.string.name_missing)).assertDoesNotExist()
        save()
        compose.onNodeWithText(text(R.string.name_missing), useUnmergedTree = true).assertExists()
        compose.onNodeWithText(text(R.string.species_missing), useUnmergedTree = true).assertExists()
        assertEquals(emptyList(), stored())

        write(R.string.name, " Nala ")
        click(text(R.string.species))
        clickInDialog("Dog")
        write(R.string.notes, "Shy")
        write(R.string.identification, "941000012345678")
        save()
        val nala = stored().single()
        assertEquals("Nala", nala.name)
        assertEquals(Animals.dog.id, nala.speciesId)
        assertEquals("Shy" to "941000012345678", nala.notes to nala.identification)
        assertTrue(isClosed)
    }

    @Test
    fun `another animal starts with a free colour and the usual species`() {
        open(Animals.nala, Animals.bimba.copy(color = SubjectPalette[1]))
        write(R.string.name, "Kira")
        save()
        val kira = stored().single { it.name == "Kira" }
        assertEquals(SubjectPalette[2], kira.color)
        assertEquals(Animals.dog.id, kira.speciesId)
    }

    @Test
    fun `everything about an animal can be changed`() {
        open(Animals.nala, edited = Animals.nala)
        write(R.string.name, "Kira")
        click(text(R.string.species))
        clickInDialog("Horse")
        compose.onNodeWithContentDescription(text(DesignR.string.color_blue)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(text(DesignR.string.color_blue)).assertIsSelected()
        compose.onNodeWithContentDescription(text(DesignR.string.icon_horse)).performScrollTo().performClick()
        click(text(R.string.photo_choose))
        compose.onNodeWithText(text(R.string.photo_change)).assertExists()
        save()
        val expected =
            Animals.nala.copy(
                name = "Kira",
                speciesId = Animals.horse.id,
                color = SubjectPalette[1],
                iconKey = "horse",
                photoUri = photos.photos.single(),
            )
        assertEquals(listOf(expected), stored())
    }

    private fun outingModeSwitch() = compose.onNode(hasText(text(DesignR.string.interval_outing)) and isToggleable())

    /** The answers are always in sight, under the explanation. */
    private fun answer(
        @StringRes id: Int,
    ) {
        compose.onNodeWithText(text(id)).performClick()
        compose.waitForIdle()
    }

    /** RF-ACT-07. */
    @Test
    fun `its collar can be faster during the outings, once the user knows what it costs`() {
        open(Animals.nala, edited = Animals.nala)
        outingModeSwitch().performScrollTo().assertIsOff().performClick()
        answer(DesignR.string.cost_decline)
        outingModeSwitch().assertIsOff().performClick()
        answer(DesignR.string.outing_mode_start)
        outingModeSwitch().assertIsOn()
        save()
        assertEquals(true, stored().single().overrides.outingModeEnabled)
    }

    @Test
    fun `turning off the outing mode leaves nothing of its own`() {
        val fast = Animals.nala.copy(overrides = SubjectOverrides(outingModeEnabled = true))
        open(fast, edited = fast)
        outingModeSwitch().performScrollTo().assertIsOn().performClick()
        outingModeSwitch().assertIsOff()
        save()
        assertEquals(SubjectOverrides(), stored().single().overrides)
    }

    @Test
    fun `a collar in a public channel can not be faster`() {
        mesh.connectionState.value =
            ConnectionState.Ready(
                GatewayTarget.Simulated("walk"),
                GatewayInfo(NodeNum(9), "2.7.15", publicChannels = setOf(0)),
            )
        runBlocking {
            nodes.update(Node(NodeNum(1)))
            nodes.assign(Animals.nala.id, NodeNum(1), clock.now())
        }
        open(Animals.nala, edited = Animals.nala)
        outingModeSwitch().performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(AppError.PublicChannel.message)).assertExists()
        outingModeSwitch().assertIsOff()
        compose.onNodeWithText(text(DesignR.string.outing_mode_question)).assertDoesNotExist()
    }

    /** RF-ANI-02. */
    @Test
    fun `the collar is chosen among the nodes, and says who will be left without it`() {
        runBlocking {
            nodes.update(Node(NodeNum(1), longName = "Collar 1"))
            nodes.update(Node(NodeNum(2), longName = "Collar 2"))
            nodes.update(Node(NodeNum(3), longName = "A neighbour"))
            nodes.setHidden(NodeNum(3), hidden = true)
            nodes.assign(Animals.nala.id, NodeNum(1), clock.now())
            nodes.assign(Animals.bimba.id, NodeNum(2), clock.now())
        }
        open(Animals.nala, Animals.bimba, edited = Animals.nala)
        shows("Collar 1")
        click(text(R.string.tracker))
        compose.onNodeWithText("A neighbour").assertDoesNotExist()
        clickInDialog("Collar 2")
        shows(text(R.string.tracker_taken, "Collar 2", "Bimba"))
        assertEquals(Animals.nala.id, runBlocking { nodes.subjectOf(NodeNum(1)) }, "Nothing changes until it is saved")
        save()
        assertEquals(null, runBlocking { nodes.subjectOf(NodeNum(1)) })
        assertEquals(Animals.nala.id, runBlocking { nodes.subjectOf(NodeNum(2)) })
    }

    @Test
    fun `a new animal can come with the collar that has just been set up`() {
        runBlocking { nodes.update(Node(NodeNum(1), longName = "Collar 1")) }
        open(Animals.nala, collar = NodeNum(1))
        shows("Collar 1")
        write(R.string.name, "Bimba")
        save()
        val bimba = runBlocking { repository.subjects.first().first { it.name == "Bimba" } }
        assertEquals(bimba.id, runBlocking { nodes.subjectOf(NodeNum(1)) })
    }

    @Test
    fun `an animal can be left without a collar`() {
        runBlocking {
            nodes.update(Node(NodeNum(1), longName = "Collar 1"))
            nodes.assign(Animals.nala.id, NodeNum(1), clock.now())
        }
        open(Animals.nala, edited = Animals.nala)
        click(text(R.string.tracker))
        clickInDialog(text(R.string.tracker_none))
        save()
        assertEquals(null, runBlocking { nodes.subjectOf(NodeNum(1)) })
    }

    @Test
    fun `without nodes it says how to get one`() {
        open()
        click(text(R.string.tracker))
        compose.onNodeWithText(text(R.string.tracker_empty)).assertIsDisplayed()
        clickInDialog(text(R.string.subjects_cancel))
        compose.onNodeWithText(text(R.string.tracker_empty)).assertDoesNotExist()
    }

    @Test
    fun `a photo that is taken out is deleted when the animal is saved`() {
        val photo = runBlocking { photos.add(picture) }.let { photos.photos.single() }
        val nala = Animals.nala.copy(photoUri = photo)
        open(nala, edited = nala)
        click(text(R.string.photo_remove))
        assertEquals(setOf(photo), photos.photos.toSet())
        save()
        assertEquals(emptySet(), photos.photos.toSet())
        assertEquals(null, stored().single().photoUri)
    }

    @Test
    fun `a picture that can not be opened is explained`() {
        open(Animals.nala, edited = Animals.nala)
        viewModel.onEvent(EditSubjectUiEvent.PhotoPicked("content://gallery/gone"))
        compose.waitForIdle()
        compose.onNodeWithText(text(DesignR.string.error_ani_001)).assertIsDisplayed()
        write(R.string.name, "Kira")
        compose.onNodeWithText(text(DesignR.string.error_ani_001)).assertDoesNotExist()
    }

    /** RF-ANI-03. */
    @Test
    fun `each setting says where it comes from, and can go back to the general one`() {
        val nala = Animals.nala.copy(overrides = SubjectOverrides(lowBatteryPct = 35, outingModeEnabled = true))
        open(nala, edited = nala)
        val inherited = text(R.string.origin_global)
        val own = text(R.string.origin_animal)
        shows(text(R.string.setting_value, meters(300), inherited))
        shows(text(R.string.setting_value, "35%", own))

        click(text(R.string.leash_distance))
        compose.onNodeWithText(text(R.string.use_global, meters(300))).assertDoesNotExist()
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        field.performTextReplacement("19")
        compose.onNodeWithText(text(DesignR.string.number_range, 20, 20_000)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.accept)).assertIsNotEnabled()
        field.performTextReplacement("500")
        clickInDialog(text(R.string.accept))
        shows(text(R.string.setting_value, meters(500), own))

        click(text(R.string.low_battery))
        clickInDialog(text(R.string.use_global, "20%"))
        shows(text(R.string.setting_value, "20%", inherited))
        save()
        assertEquals(SubjectOverrides(leashDistanceM = 500, outingModeEnabled = true), stored().single().overrides)
    }

    @Test
    fun `distances are written in the units of the user`() {
        runBlocking { settings.set(Defaults.UI_UNITS, Units.IMPERIAL) }
        open(Animals.nala, edited = Animals.nala)
        click(text(R.string.leash_distance))
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        field.assertTextContains("984")
        field.performTextReplacement("1000")
        clickInDialog(text(R.string.accept))
        save()
        assertEquals(305, stored().single().overrides.leashDistanceM)
    }

    /** RF-ANI-06. */
    @Test
    fun `a colour that is hard to see brings a warning and a similar one`() {
        val pale = Animals.nala.copy(color = ColorArgb(0xFFFF_E082))
        open(pale, edited = pale)
        shows(text(R.string.color_warning))
        click(text(R.string.color_better))
        compose.onNodeWithText(text(R.string.color_warning)).assertDoesNotExist()
        save()
        val color = stored().single().color
        assertNotEquals(pale.color, color)
        assertTrue(SubjectColorCheck.isVisible(color))
    }

    private fun slide(
        @StringRes name: Int,
        value: Float,
    ) {
        val slider =
            compose.onNode(
                hasContentDescription(text(name)) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress),
            )
        slider.performSemanticsAction(SemanticsActions.SetProgress) { check(it(value)) }
    }

    @Test
    fun `any colour can be mixed`() {
        open(Animals.nala, edited = Animals.nala)
        click(text(R.string.color_other))
        slide(R.string.color_hue, 120f)
        slide(R.string.color_saturation, 1f)
        slide(R.string.color_brightness, 0.5f)
        clickInDialog(text(R.string.accept))
        compose.onNodeWithContentDescription(text(R.string.color_own)).assertIsSelected()
        save()
        assertEquals(ColorArgb(0xFF00_8000), stored().single().color)
    }

    @Test
    fun `leaving asks only if there is something to lose`() {
        open(Animals.nala, edited = Animals.nala)
        write(R.string.name, "Kira")
        goBack()
        compose.onNodeWithText(text(R.string.discard_title)).assertIsDisplayed()
        clickInDialog(text(R.string.keep_editing))
        assertFalse(isClosed)
        compose.onNodeWithContentDescription(text(DesignR.string.go_back)).performClick()
        clickInDialog(text(R.string.discard))
        assertTrue(isClosed)
        assertEquals(listOf(Animals.nala), stored())
    }

    @Test
    fun `going back from an animal that has not changed asks nothing`() {
        open(Animals.nala, edited = Animals.nala)
        compose.onNodeWithContentDescription(text(DesignR.string.go_back)).performClick()
        assertTrue(isClosed)
    }

    @Test
    fun `deleting an animal needs a second touch`() {
        open(Animals.nala, Animals.bimba, edited = Animals.nala)
        click(text(R.string.delete))
        clickInDialog(text(R.string.subjects_cancel))
        assertEquals(2, stored().size)
        click(text(R.string.delete))
        clickInDialog(text(R.string.delete))
        assertEquals(listOf(Animals.bimba), stored())
        assertTrue(isClosed)
    }

    /** RF-ANI-05. */
    @Test
    fun `an archived animal leaves its collar, and can come back`() {
        runBlocking {
            nodes.update(Node(NodeNum(1), longName = "Collar 1"))
            nodes.assign(Animals.nala.id, NodeNum(1), clock.now())
        }
        open(Animals.nala, edited = Animals.nala)
        write(R.string.name, "Nala II")
        click(text(R.string.archive))
        clickInDialog(text(R.string.archive))
        assertTrue(isClosed)
        assertEquals(listOf(Animals.nala.copy(name = "Nala II", archived = true)), stored())
        assertEquals(null, runBlocking { nodes.subjectOf(NodeNum(1)) })
    }

    @Test
    fun `an archived animal can be restored, and has no collar meanwhile`() {
        val archived = Animals.nala.copy(archived = true)
        open(archived, edited = archived)
        shows(text(R.string.archived_note))
        compose.onNodeWithText(text(R.string.tracker)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.archive)).assertDoesNotExist()
        click(text(R.string.restore))
        assertTrue(isClosed)
        assertEquals(listOf(Animals.nala), stored())
    }

    @Test
    fun `the species can be edited from the form`() {
        open()
        compose.onNodeWithText(text(R.string.delete)).assertDoesNotExist()
        click(text(R.string.species))
        clickInDialog(text(R.string.species_edit))
        assertTrue(hasOpenedSpecies)
    }

    @Test
    fun `what was written survives the end of the process`() {
        open(Animals.nala, edited = Animals.nala)
        write(R.string.name, "Kira")
        viewModel.onEvent(EditSubjectUiEvent.IconChosen("star"))
        val later = newViewModel(Animals.nala.id.value)
        compose.waitForIdle()
        later.onEvent(EditSubjectUiEvent.SaveClicked)
        compose.waitForIdle()
        assertEquals(listOf(Animals.nala.copy(name = "Kira", iconKey = "star")), stored())
    }

    @Test
    fun `an animal that no longer exists closes the form`() {
        open(Animals.nala, edited = Animals.bimba)
        assertTrue(isClosed)
    }

    private fun shows(text: String) {
        compose.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    /** SDD §15.2. */
    @Test
    fun `the form warns about a collar with another key, and the user can trust it without saving`() {
        val collar = Node(NodeNum(1), longName = "Collar 1", publicKey = PublicKey("b2xk"))
        runBlocking {
            nodes.update(collar)
            nodes.assign(Animals.nala.id, collar.num, clock.now())
            nodes.update(collar.copy(publicKey = PublicKey("bmV3")))
        }
        open(Animals.nala, edited = Animals.nala)
        click(text(R.string.key_trust))
        assertEquals(Animals.nala.id, runBlocking { nodes.subjectOf(collar.num) })
        compose.onNodeWithText(text(R.string.key_trust)).assertDoesNotExist()
        assertFalse(isClosed)
    }
}
