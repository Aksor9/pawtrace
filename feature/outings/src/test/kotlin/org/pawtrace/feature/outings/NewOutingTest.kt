package org.pawtrace.feature.outings

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.testing.FakeAndroid
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Subject
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.outings.start.NewOutingRoute
import org.pawtrace.feature.outings.start.NewOutingViewModel
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import org.pawtrace.core.designsystem.R as DesignR

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class NewOutingTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bench = Bench()
    private val saved = SavedStateHandle()
    private val android = FakeAndroid()
    private val opened = mutableListOf<String>()

    @Before
    fun setUp() = shadowOf(app).grantPermissions(POST_NOTIFICATIONS)

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    private fun open(outingMode: OutingMode = bench.outingMode) {
        val viewModel = with(bench) { NewOutingViewModel(saved, keeper, outingMode, checks, settings, clock) }
        val links =
            NewOutingLinks(
                onBack = { opened += "back" },
                onStarted = { opened += "started" },
                onOpenGateways = { opened += "gateways" },
                onOpenMaps = { opened += "maps" },
                onAddSubject = { opened += "animal" },
            )
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                PawTraceTheme { NewOutingRoute(links, viewModel = viewModel) }
            }
        }
        compose.waitForIdle()
    }

    private fun animal(name: String) = compose.onNode(hasText(name) and isToggleable()).performScrollTo()

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun start(
        @StringRes button: Int = R.string.new_outing_start_anyway,
    ) {
        compose.onNodeWithText(text(button)).performClick()
        compose.waitForIdle()
    }

    private fun write(
        @StringRes field: Int,
        value: String,
    ) = compose.onNode(hasSetTextAction() and hasText(text(field))).performScrollTo().performTextReplacement(value)

    @Test
    fun `those that wear a collar go, and a name is not needed`() {
        bench.hearNala()
        open()
        animal("Nala").assertIsOn()
        animal("Bimba").assertIsOff()
        start()
        assertEquals(listOf("started"), opened)
        val outing = assertNotNull(bench.active())
        assertEquals(app.dayText(Samples.START), outing.name)
        assertEquals(setOf(bench.nala.id), outing.subjects)
        assertEquals(Samples.START, outing.startedAt)
    }

    @Test
    fun `the user chooses the name, who goes and from when`() {
        open()
        animal("Bimba").performClick()
        compose.onNodeWithText(text(R.string.check_no_tracker)).performScrollTo().assertIsDisplayed()
        animal("Nala").performClick()
        write(R.string.new_outing_name, "Ordesa")
        write(R.string.new_outing_previous_label, "61")
        compose.onNodeWithText(text(R.string.new_outing_start_anyway)).assertIsNotEnabled()
        write(R.string.new_outing_previous_label, "20")
        start()
        val outing = assertNotNull(bench.active())
        assertEquals("Ordesa", outing.name)
        assertEquals(setOf(bench.bimba.id), outing.subjects)
        assertEquals(Samples.START - 20.minutes, outing.startedAt)
    }

    @Test
    fun `what the user wrote survives the end of the process`() {
        runBlocking { bench.settings.set(Defaults.OUTING_INCLUDE_PREVIOUS_MIN, 5) }
        saved["draft"] = """{"name":"Aneto","goers":["${bench.bimba.id.value}"]}"""
        open()
        animal("Nala").assertIsOff()
        animal("Bimba").assertIsOn()
        compose.onNodeWithText("Aneto").performScrollTo().assertIsDisplayed()
        start()
        assertEquals(Samples.START - 5.minutes, assertNotNull(bench.active()).startedAt)
    }

    @Test
    fun `an outing needs someone who goes`() {
        open()
        animal("Nala").performClick()
        compose.onNodeWithText(text(R.string.new_outing_nobody)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.new_outing_start_anyway)).assertIsNotEnabled()
        animal("Nala").performClick()
        compose.onNodeWithText(text(R.string.new_outing_start_anyway)).assertIsEnabled()
    }

    @Test
    fun `without animals it offers to add one`() {
        runBlocking {
            bench.subjects.delete(bench.nala.id)
            bench.subjects.delete(bench.bimba.id)
        }
        open()
        click(text(R.string.new_outing_add_animal))
        assertEquals(listOf("animal"), opened)
    }

    @Test
    fun `each thing that is missing says what to do`() {
        open()
        click(text(R.string.check_gateway_open))
        click(text(R.string.check_map_open))
        assertEquals(listOf("gateways", "maps"), opened)
        compose.onNodeWithText(text(R.string.new_outing_missing)).assertIsDisplayed()

        bench.connect()
        compose.onNodeWithText(text(R.string.check_gateway_ready)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.check_gateway_open)).assertDoesNotExist()
    }

    @Test
    fun `a collar without a GPS fix says when it had the last one`() {
        bench.hearNala()
        bench.clock.advanceBy(2.hours)
        runBlocking { bench.nodes.update(Node(NodeNum(1), lastHeardAt = bench.clock.now())) }
        open()
        val sentence = text(R.string.check_no_fix, "2 h 0 min ago")
        compose.onNodeWithText(sentence).performScrollTo().assertIsDisplayed()
    }

    /** Android says nothing when the user changes them. */
    @Test
    fun `the notifications are looked at again after allowing them`() {
        val blocked = AppError.NotificationsBlocked
        bench.notifier.allowed = false
        open()
        compose.onNodeWithText(text(blocked.message)).performScrollTo().assertIsDisplayed()
        bench.notifier.allowed = true
        click(text(blocked.suggestedAction.label))
        compose.onNodeWithText(text(R.string.check_notifications_ready)).performScrollTo().assertIsDisplayed()
    }

    private fun outingMode() = compose.onNode(hasText(text(DesignR.string.interval_outing)) and isToggleable())

    private fun hasOutingMode() =
        runBlocking {
            bench.subjects.subjects
                .first()
                .single { it.id == bench.nala.id }
                .overrides.outingModeEnabled
        }

    /** RF-ACT-07. */
    @Test
    fun `before a collar is faster, the user knows what it costs`() {
        open()
        outingMode().performScrollTo().assertIsOff().performClick()
        compose.onNodeWithText(text(DesignR.string.outing_mode_question)).assertExists()
        compose.onNodeWithText(text(DesignR.string.cost_decline)).performClick()
        compose.waitForIdle()
        assertNull(hasOutingMode())

        outingMode().performClick()
        compose.onNodeWithText(text(DesignR.string.outing_mode_start)).performClick()
        compose.waitForIdle()
        assertEquals(true, hasOutingMode())
        outingMode().assertIsOn().performClick()
        compose.waitForIdle()
        assertNull(hasOutingMode())
        // The one that stays at home does not need it.
        animal("Nala").performClick()
        outingMode().assertDoesNotExist()
    }

    @Test
    fun `in a public channel the outing mode can only be turned off`() {
        bench.connect(publicChannels = setOf(0))
        open()
        outingMode().performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(text(AppError.PublicChannel.message)).assertExists()
        runBlocking { bench.outingMode.set(bench.nala.id, isOn = true) }
        outingMode().assertIsOn().performClick()
        compose.waitForIdle()
        assertNull(hasOutingMode())
    }

    @Test
    fun `if the outing mode can not be saved, it can be tried again`() {
        var isBroken = true
        val storage =
            object : SubjectRepository by bench.subjects {
                override suspend fun save(subject: Subject): AppResult<Unit> =
                    if (isBroken) AppResult.Err(AppError.Storage("")) else bench.subjects.save(subject)
            }
        open(bench.outingModeOf(storage))
        outingMode().performScrollTo().performClick()
        compose.onNodeWithText(text(DesignR.string.outing_mode_start)).performClick()
        compose.waitForIdle()
        val problem = AppError.Storage("")
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        isBroken = false
        compose.onNodeWithText(text(problem.suggestedAction.label)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(problem.message)).assertDoesNotExist()
        assertEquals(true, hasOutingMode())
        assertNull(bench.active())
    }

    @Test
    fun `an outing in progress has to end before`() {
        open()
        val first = runBlocking { bench.keeper.start("Ordesa", setOf(bench.bimba.id)) }.getOrNull()
        start()
        val problem = AppError.OutingInProgress
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        assertEquals(first, bench.active())
        compose.onNodeWithText(text(problem.suggestedAction.label)).performClick()
        assertEquals(listOf("back"), opened)
    }

    @Test
    fun `it asks for the notifications first, and starts whatever the answer`() {
        shadowOf(app).denyPermissions(POST_NOTIFICATIONS)
        android.allows = false
        open()
        start()
        assertEquals(listOf(setOf(POST_NOTIFICATIONS)), android.asked)
        assertNotNull(bench.active())
    }
}
