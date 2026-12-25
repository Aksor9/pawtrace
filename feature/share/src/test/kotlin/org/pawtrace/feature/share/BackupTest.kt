package org.pawtrace.feature.share

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.share.backup.BackupRoute
import org.pawtrace.feature.share.backup.BackupUiEvent
import org.pawtrace.feature.share.backup.BackupViewModel
import org.pawtrace.feature.share.restore.RestoreRoute
import org.pawtrace.feature.share.restore.RestoreViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

private const val FILE = "content://cloud/7"
private const val PASSWORD = "perras de montaña"

/** From the screen of a phone to that of another one, with the lock and the file picker of Android. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class BackupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val old = Phone()
    private val new = Phone(old.files)
    private val files = old.files.files
    private val saving by lazy { BackupViewModel(old.backups, old.settings, old.clock) }
    private var isRestoring by mutableStateOf(false)
    private var isClosed = false

    private fun open() {
        compose.setLocked(true)
        val restoring = RestoreViewModel(new.backups, new.settings, new.clock)
        compose.setContent {
            PawTraceTheme {
                if (isRestoring) {
                    RestoreRoute({ isClosed = true }, viewModel = restoring)
                } else {
                    BackupRoute({}, viewModel = saving)
                }
            }
        }
    }

    private fun fill() {
        old.createChannel("Perras")
        old.addAnimal("Luna", collar = 7)
        old.addAnimal("Nala", collar = 8)
        old.goOut("Peña", mapOf("Luna" to 3))
    }

    private fun write(password: String) =
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement(password)

    private fun openFile(address: String = FILE) {
        isRestoring = true
        compose.click(R.string.restore_open_file)
        compose.answer(address)
    }

    private fun animalsOf(phone: Phone) = runBlocking { phone.subjects.subjects.first() }.map { it.name }.toSet()

    @Test
    fun `with a password, another phone ends up as this one`() {
        fill()
        new.createChannel("Gatas")
        open()
        compose.shows(compose.text(R.string.backup_without_keys))
        write("corta")
        compose.onNodeWithText(compose.text(R.string.backup_save)).performScrollTo().assertIsNotEnabled()
        write(PASSWORD)
        compose.shows(compose.text(R.string.backup_with_keys))
        compose.click(R.string.backup_save)
        // The lock comes first.
        compose.answer()
        val asked = compose.answer(FILE)
        assertEquals("pawtrace-backup-2026-01-01.jsonl", asked.getStringExtra(Intent.EXTRA_TITLE))
        compose.shows(compose.text(R.string.backup_saved))
        assertFalse("Luna" in files.getValue(FILE))

        openFile()
        write("otra cosa")
        compose.click(R.string.share_password_open)
        compose.shows(compose.text(DesignR.string.error_exp_004))
        write(PASSWORD)
        compose.click(R.string.share_password_open)
        compose.shows("2 animals")
        compose.shows("3 positions")
        compose.shows(compose.text(R.string.restore_replaces_channel, "Perras", "Gatas"))
        assertEquals(emptySet(), animalsOf(new), "Nothing changes before the user has seen it")
        compose.click(R.string.restore_action)
        compose.shows(compose.text(R.string.restore_done))
        assertEquals(setOf("Luna", "Nala"), animalsOf(new))
        assertEquals("Perras", new.channel?.name)
        compose.click(R.string.restore_finish)
        assertTrue(isClosed)
    }

    @Test
    fun `without a password there are no keys, and without history no positions`() {
        fill()
        new.addAnimal("Luna", collar = 7)
        open()
        compose.click(R.string.backup_history)
        compose.click(R.string.backup_save)
        compose.answer(FILE)
        compose.shows(compose.text(R.string.backup_saved))

        openFile()
        compose.shows(compose.text(R.string.restore_no_history))
        compose.shows(compose.text(R.string.restore_no_channel))
        compose.shows(compose.activity.resources.getQuantityString(R.plurals.restore_known, 1, 1))
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.shows(compose.text(R.string.restore_why))
        assertEquals(setOf("Luna"), animalsOf(new))
        assertFalse(isClosed)
        openFile()
        compose.click(R.string.restore_action)
        compose.shows(compose.text(R.string.restore_done))
        assertNull(new.channel)
    }

    /** SDD §15.2. */
    @Test
    fun `the keys are only for the owner of the phone`() {
        fill()
        open()
        write(PASSWORD)
        compose.click(R.string.backup_save)
        compose.answer(result = Activity.RESULT_CANCELED)
        compose.setLocked(false)
        compose.click(R.string.backup_save)
        compose.shows(compose.text(R.string.backup_no_lock))
        saving.onEvent(BackupUiEvent.FileChosen(FILE))
        compose.shows(compose.text(R.string.share_interrupted))
        assertEquals(emptyMap(), files.toMap())
    }

    @Test
    fun `what is restored is what the screen shows`() {
        fill()
        val another = Phone(old.files).apply { addAnimal("Rex", collar = 9) }
        runBlocking {
            old.backups.save(FILE, withHistory = true, PASSWORD)
            another.backups.save("content://cloud/8", withHistory = true, password = null)
        }
        open()
        openFile()
        write(PASSWORD)
        val gate = CompletableDeferred<Unit>()
        old.files.beforeReading = { if (it == FILE) gate.await() }
        compose.click(R.string.share_password_open)
        compose.shows(compose.text(R.string.restore_reading))
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }

        openFile("content://cloud/8")
        compose.shows("1 animal")
        gate.complete(Unit)
        compose.click(R.string.restore_action)
        compose.shows(compose.text(R.string.restore_done))
        assertEquals(setOf("Rex"), animalsOf(new))
    }

    @Test
    fun `another file changes nothing`() {
        files[FILE] = "hello"
        open()
        openFile()
        compose.shows(compose.text(DesignR.string.error_exp_001))
        compose.click(R.string.restore_open_file)
        compose.answer("")
        compose.shows(compose.text(DesignR.string.error_gen_003))
    }

    @Test
    fun `the demo has nothing to save nor to restore`() {
        runBlocking {
            listOf(old, new).forEach { it.settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.SIMULATOR) }
        }
        open()
        compose.onNodeWithText(compose.text(R.string.backup_demo)).assertIsDisplayed()
        isRestoring = true
        compose.onNodeWithText(compose.text(R.string.restore_title)).assertIsDisplayed()
        compose.onNodeWithText(compose.text(R.string.backup_demo)).assertIsDisplayed()
    }
}
