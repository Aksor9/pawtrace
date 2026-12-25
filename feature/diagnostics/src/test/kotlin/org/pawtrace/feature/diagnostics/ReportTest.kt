package org.pawtrace.feature.diagnostics

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.diagnostics.CrashReport
import org.pawtrace.core.domain.diagnostics.PhoneInfo
import org.pawtrace.core.domain.diagnostics.SupportLogs
import org.pawtrace.core.domain.diagnostics.SupportRecords
import org.pawtrace.core.domain.diagnostics.SupportReport
import org.pawtrace.core.model.Node
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeCrashReports
import org.pawtrace.core.testing.fake.FakeEventLog
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPacketLog
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.pawtrace.feature.diagnostics.report.CrashNotice
import org.pawtrace.feature.diagnostics.report.CrashNoticeViewModel
import org.pawtrace.feature.diagnostics.report.ReportRoute
import org.pawtrace.feature.diagnostics.report.ReportUiEvent
import org.pawtrace.feature.diagnostics.report.ReportViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** What the user can give to those who help (RF-DIA-02). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h1200dp")
class ReportTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val crashes = FakeCrashReports()
    private val files = InMemoryTextFiles()
    private val report =
        SupportReport(
            SupportLogs(FakeEventLog(), crashes, InMemoryPacketLog()),
            SupportRecords(nodes, positions, InMemorySettingsRepository()),
            FakeMeshGateway(),
            PhoneInfo("0.13.0", "Google Pixel 7", "14"),
            SecretMasker(),
            FakeClock(Samples.START),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val viewModel by lazy {
        ReportViewModel(report, crashes, files, TestDispatcherProvider(UnconfinedTestDispatcher()))
    }

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun open() {
        compose.setContent { PawTraceTheme { ReportRoute({}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun save(address: String) {
        viewModel.onEvent(ReportUiEvent.FileChosen(address))
        compose.waitForIdle()
    }

    @Test
    fun `the user reads the same that goes to the file`() {
        open()
        compose.onNodeWithText("Phone: Google Pixel 7").assertIsDisplayed()
        save("content://cloud/7")
        compose.onNodeWithText(text(R.string.report_saved)).assertIsDisplayed()
        val lines = files.files.getValue("content://cloud/7").lines()
        assertContains(lines, "Phone: Google Pixel 7")
        assertContains(lines, "It has no places.")
    }

    @Test
    fun `the places are there only after asking for them`() {
        runBlocking {
            nodes.update(Node(Samples.NODE))
            nodes.assign(Samples.subject("Nala").id, Samples.NODE, Samples.START)
            positions.ingest(Samples.fix(0))
        }
        val place = Samples.fix(0).position.latitudeText
        open()
        save("without")
        assertFalse(place in files.files.getValue("without"))
        compose.onNodeWithText(text(R.string.report_places)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.report_places_in)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.report_saved)).assertDoesNotExist()
        save("with")
        assertContains(files.files.getValue("with"), place)
    }

    @Test
    fun `it says when the file could not be written`() {
        open()
        save("")
        compose.onNodeWithText(text(AppError.NotFound("file").message)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `after a failure the app tells it once`() {
        crashes.last.value = CrashReport(Samples.START, "0.12.0", "java.lang.Error: Broken")
        var reports = 0
        val notice = CrashNoticeViewModel(crashes)
        compose.setContent { PawTraceTheme { CrashNotice({ reports++ }, notice) } }
        compose.onNodeWithText(text(R.string.crash_open)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.crash_text)).assertDoesNotExist()
        assertEquals(listOf(1, true), listOf(reports, crashes.last.value?.isSeen))
    }

    @Test
    fun `the user can leave the failure for later, and it stays in the report`() {
        crashes.last.value = CrashReport(Samples.START, "0.12.0", "java.lang.Error: Broken")
        open()
        val failure = with(context) { text(R.string.report_failure, dayText(Samples.START), timeOf()) }
        compose.onNodeWithText(failure).assertIsDisplayed()
        save("file")
        assertContains(files.files.getValue("file"), "java.lang.Error: Broken")
        assertEquals(true, crashes.last.value?.isSeen, "They are reading it")
    }

    private fun Context.timeOf() = momentText(Samples.START, Samples.START)

    @Test
    fun `without a failure there is nothing to tell`() {
        val notice = CrashNoticeViewModel(crashes)
        compose.setContent { PawTraceTheme { CrashNotice({}, notice) } }
        compose.onNodeWithText(text(R.string.crash_text)).assertDoesNotExist()
    }
}
