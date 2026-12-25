package org.pawtrace.feature.share

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.testing.FakeAndroid
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.sharing.QrText
import org.pawtrace.core.testing.fake.InMemoryTextFiles
import org.pawtrace.feature.share.join.JoinGroupActions
import org.pawtrace.feature.share.join.JoinGroupLinks
import org.pawtrace.feature.share.join.JoinGroupRoute
import org.pawtrace.feature.share.join.JoinGroupScreen
import org.pawtrace.feature.share.join.JoinGroupUiEvent
import org.pawtrace.feature.share.join.JoinGroupUiState
import org.pawtrace.feature.share.join.JoinGroupViewModel
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

/** From the group of one phone to that of another one. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class JoinGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val android = FakeAndroid()
    private val friend =
        Phone().apply {
            createChannel("Montaña")
            addAnimal("Luna", collar = 0xA1B2_C3D4)
        }
    private val phone = Phone()
    private val files = InMemoryTextFiles()
    private val viewModel = JoinGroupViewModel(phone.sharing, phone.import, files)
    private var hasOpenedSetup = false
    private var hasGoneBack = false
    private val links = JoinGroupLinks({ hasGoneBack = true }, { hasOpenedSetup = true })

    private val animals get() = runBlocking { phone.subjects.subjects.first() }.map { it.name }

    private fun document(password: String? = null) =
        runBlocking {
            val group = (friend.sharing.own.first() as AppResult.Ok).value
            friend.sharing.write(assertNotNull(group), password)
        }

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = compose.activity.getString(id, *arguments)

    /** Everything but the camera, which here sees what the test wants. */
    private fun scan() {
        compose.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val actions = JoinGroupActions(viewModel::onEvent, links = links)
            PawTraceTheme { JoinGroupScreen(state, actions, camera = { Box(it.testTag("camera")) }) }
        }
        viewModel.onEvent(JoinGroupUiEvent.ScanClicked(isCameraAllowed = true))
        camera.assertIsDisplayed()
    }

    private val camera get() = compose.onNodeWithTag("camera")

    private fun see(text: String) = compose.runOnIdle { viewModel.onEvent(JoinGroupUiEvent.CodeSeen(Secret(text))) }

    private fun shows(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun click(
        @StringRes text: Int,
    ) = compose.onNodeWithText(text(text)).performScrollTo().performClick()

    private fun join() = click(R.string.join_group_join)

    /** UJ-06. */
    @Test
    fun `the user sees what changes, and then has the same animals as the friend`() {
        scan()
        see(QrText.of(document()))
        camera.assertDoesNotExist()
        shows("Montaña")
        shows("Luna")
        shows(text(R.string.join_group_new_channel))
        shows(text(R.string.join_group_animal_new))
        assertNull(phone.channel)
        assertEquals(emptyList(), animals)

        join()
        shows(text(R.string.join_group_done, "Montaña"))
        assertEquals(friend.channel, phone.channel)
        assertEquals(listOf("Luna"), animals)
        click(R.string.join_group_set_up)
        assertTrue(hasOpenedSetup)
    }

    @Test
    fun `the same group again changes nothing`() {
        scan()
        see(QrText.of(document()))
        join()
        viewModel.onEvent(JoinGroupUiEvent.ScanClicked(isCameraAllowed = true))
        see(QrText.of(document()))
        shows(text(R.string.join_group_same_channel))
        shows(text(R.string.join_group_animal_same))
        shows(text(R.string.join_group_nothing))
        click(R.string.join_group_finish)
        assertTrue(hasGoneBack)
    }

    @Test
    fun `it says which channel and which collar are lost`() {
        phone.createChannel("Perras")
        phone.addAnimal("Kira", collar = 0xA1B2_C3D4)
        phone.addAnimal("Luna", collar = 0xBEEF)
        friend.addAnimal("Nala", collar = 0xBEEF)
        scan()
        see(QrText.of(document()))
        shows(text(R.string.join_group_replaces, "Perras"))
        compose.onNodeWithText(text(R.string.join_group_animal_collar), substring = true).assertExists()
        compose.onNodeWithText(text(R.string.join_group_loses_collar, "Kira"), substring = true).assertExists()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        shows(text(R.string.join_group_why))
        assertEquals("Perras", phone.channel?.name)
    }

    @Test
    fun `the camera goes on after the code of something else`() {
        scan()
        shows(text(R.string.join_group_point))
        see("https://example.org")
        shows(text(DesignR.string.error_exp_001))
        camera.assertIsDisplayed()
        see(QrText.of(document()))
        shows("Luna")
    }

    @Test
    fun `it asks for the password as many times as needed`() {
        scan()
        see(QrText.of(document(password = "tres perras")))
        shows(text(R.string.join_group_locked))
        val open = compose.onNodeWithText(text(R.string.share_password_open)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("tres gatas")
        open.performClick()
        compose.onNodeWithText(text(DesignR.string.error_exp_004), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("tres perras")
        open.performClick()
        shows("Luna")
    }

    private fun openRoute(withFakeAndroid: Boolean) =
        compose.setContent {
            PawTraceTheme {
                if (withFakeAndroid) {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                        JoinGroupRoute(links, Modifier, viewModel)
                    }
                } else {
                    JoinGroupRoute(links, Modifier, viewModel)
                }
            }
        }

    @Test
    fun `without the camera, a file does the same`() {
        openRoute(withFakeAndroid = false)
        files.files["content://cloud/7"] = document()
        click(R.string.join_group_open_file)
        compose.runOnIdle {
            val question = assertNotNull(shadowOf(compose.activity).nextStartedActivityForResult).intent
            val chosen = Intent().setData(Uri.parse("content://cloud/7"))
            shadowOf(compose.activity).receiveResult(question, Activity.RESULT_OK, chosen)
        }
        shows("Luna")
    }

    @Test
    fun `the camera is only for those who want it`() {
        android.allows = false
        openRoute(withFakeAndroid = true)
        click(R.string.join_group_scan)
        shows(text(DesignR.string.error_exp_006))
        compose.onNodeWithText(text(DesignR.string.action_allow_camera)).performClick()
        assertEquals(List(2) { setOf(Manifest.permission.CAMERA) }, android.asked)
        shows(text(R.string.join_group_open_file))
    }

    @Test
    fun `a phone without a camera says so`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        openRoute(withFakeAndroid = true)
        click(R.string.join_group_scan)
        compose.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value.let { it is JoinGroupUiState.Start && it.error != null }
        }
        shows(text(DesignR.string.error_exp_007))
    }
}
