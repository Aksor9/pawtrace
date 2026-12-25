package org.pawtrace.feature.share

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.testing.ImmediateDispatchers
import org.pawtrace.feature.share.group.ShareGroupRoute
import org.pawtrace.feature.share.group.ShareGroupUiEvent
import org.pawtrace.feature.share.group.ShareGroupViewModel
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

/** The whole screen, with the lock and the file picker of the phone. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class ShareGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val phone = Phone()
    private val files = phone.files
    private var hasOpenedGroup = false
    private lateinit var viewModel: ShareGroupViewModel

    private val isSecure: Boolean get() = compose.activity.window.attributes.flags and FLAG_SECURE != 0

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = compose.activity.getString(id, *arguments)

    private fun open(animals: Int = 1) {
        phone.createChannel("Perras")
        // Those that look alike take almost no room.
        repeat(animals) { phone.addAnimal("Luna ${Random(it).nextLong()}", collar = 0xA1B2_0000L + it) }
        show()
    }

    private fun show() {
        shadowOf(compose.activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        viewModel = ShareGroupViewModel(phone.sharing, files, ImmediateDispatchers)
        compose.setContent { PawTraceTheme { ShareGroupRoute({ hasOpenedGroup = true }, {}, viewModel = viewModel) } }
    }

    private fun shows(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun click(
        @StringRes text: Int,
    ) = compose.onNodeWithText(text(text)).performScrollTo().performClick()

    /** What Android answers to what the app has asked for. */
    private fun answer(
        result: Int = Activity.RESULT_OK,
        data: Intent? = null,
    ): Intent =
        compose.runOnIdle {
            val question = assertNotNull(shadowOf(compose.activity).nextStartedActivityForResult).intent
            shadowOf(compose.activity).receiveResult(question, result, data)
            question
        }

    private fun code() = compose.onNodeWithContentDescription(text(R.string.share_group_code, "Perras"))

    /** SDD §15.2: with the lock of the phone, without pictures, and only while it is on the screen. */
    @Test
    fun `the code is only for the owner of the phone`() {
        open()
        shows(text(R.string.share_group_warning))
        click(R.string.share_group_show_code)
        answer(Activity.RESULT_CANCELED)
        code().assertDoesNotExist()
        click(R.string.share_group_show_code)
        answer()
        code().assertIsDisplayed()
        shows(text(R.string.share_group_warning))
        assertTrue(isSecure)

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        code().assertDoesNotExist()
    }

    @Test
    fun `going back from the code leads to the choice, and not out of the screen`() {
        open()
        click(R.string.share_group_show_code)
        answer()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        code().assertDoesNotExist()
        shows(text(R.string.share_group_why))
        click(R.string.share_group_show_code)
        answer()
        click(R.string.share_group_hide_code)
        code().assertDoesNotExist()
    }

    @Test
    fun `a file goes where the user wants, and only opens with the password`() {
        open()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("corta")
        shows(text(R.string.share_password_short, 8))
        compose.onNodeWithText(text(R.string.share_group_show_code)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.share_group_save_file)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("tres perras")
        compose.onNodeWithText(text(R.string.share_group_save_file)).assertIsEnabled()

        click(R.string.share_group_save_file)
        answer()
        val chosen = answer(data = Intent().setData(Uri.parse("content://cloud/7")))
        assertEquals("pawtrace-group.json", chosen.getStringExtra(Intent.EXTRA_TITLE))
        shows(text(R.string.share_group_saved))
        val document = files.files.getValue("content://cloud/7")
        assertEquals(AppResult.Err(AppError.PasswordNeeded), read(document))
        assertEquals("Perras", assertIs<AppResult.Ok<*>>(read(document, "tres perras")).let { phone.channel?.name })
    }

    private fun read(
        document: String,
        password: String? = null,
    ) = runBlocking { phone.sharing.read(document, password) }

    @Test
    fun `without the lock of the phone, nobody shares anything`() {
        open()
        shadowOf(compose.activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(false)
        click(R.string.share_group_show_code)
        shows(text(R.string.share_group_no_lock))
        code().assertDoesNotExist()
    }

    @Test
    fun `too many animals for a code still fit in a file`() {
        open(animals = 150)
        click(R.string.share_group_show_code)
        answer()
        shows(text(R.string.share_group_too_big))
        click(R.string.share_group_save_file)
        answer()
        answer(data = Intent().setData(Uri.parse("content://cloud/7")))
        shows(text(R.string.share_group_saved))
    }

    @Test
    fun `the user can not write there, and says another place`() {
        open()
        click(R.string.share_group_save_file)
        answer()
        // The file picker of some phones gives nothing.
        answer(data = Intent().setData(Uri.EMPTY))
        shows(text(DesignR.string.error_gen_003))
    }

    /** The password that the user wrote is no longer there, and the file would open without it. */
    @Test
    fun `a file that another life of the app asked for has nothing`() {
        open()
        viewModel.onEvent(ShareGroupUiEvent.FileChosen("content://cloud/7"))
        shows(text(R.string.share_interrupted))
        assertEquals(emptyMap(), files.files.toMap())
    }

    @Test
    fun `without a channel there is no group`() {
        show()
        compose.onNodeWithText(text(R.string.share_group_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.share_group_create)).performClick()
        assertTrue(hasOpenedGroup)
    }
}
