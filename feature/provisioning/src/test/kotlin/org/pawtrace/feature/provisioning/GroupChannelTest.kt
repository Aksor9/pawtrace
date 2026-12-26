package org.pawtrace.feature.provisioning

import android.app.Activity
import android.app.KeyguardManager
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import org.pawtrace.feature.provisioning.group.GroupChannelLinks
import org.pawtrace.feature.provisioning.group.GroupChannelRoute
import org.pawtrace.feature.provisioning.group.GroupChannelViewModel
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.io.encoding.Base64
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The whole screen, with the lock of the phone. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class GroupChannelTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val own = NodeChannel("friends", Secret(ByteArray(32) { 9 }), isPublic = false, positionPrecisionBits = 32)
    private val mesh = FakeMeshGateway(localConfig = NodeConfiguration(mainChannel = own))
    private val channels = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
    private val settings = InMemorySettingsRepository()
    private var hasOpenedSetup = false
    private val opened = mutableListOf<String>()

    private val stored: GroupChannel?
        get() = runBlocking { (channels.read() as AppResult.Ok).value }

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = compose.activity.getString(id, *arguments)

    private fun open(isConnected: Boolean = false) {
        if (isConnected) {
            val info = GatewayInfo(NodeNum(7), "2.7.0")
            mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), info)
        }
        val setup = NodeSetup(mesh, JsonHardwareRegistry(), DefaultProtocolProfile.value, nodePins())
        val viewModel = GroupChannelViewModel(mesh, channels, setup, settings)
        val links = GroupChannelLinks({}, { hasOpenedSetup = true }, { opened += "share" }, { opened += "join" })
        compose.setContent { PawTraceTheme { GroupChannelRoute(links, viewModel = viewModel) } }
    }

    private fun click(
        @StringRes text: Int,
    ) = compose.onNodeWithText(text(text)).performClick()

    private fun shows(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun write(name: String) = compose.onNode(hasSetTextAction()).performTextReplacement(name)

    @Test
    fun `creates a channel, and then it goes to the nodes`() {
        open()
        val create = compose.onNodeWithText(text(R.string.group_create))
        create.assertIsNotEnabled()
        write("Perras de Ana")
        shows(text(R.string.group_name_too_long))
        create.assertIsNotEnabled()
        write("Perras")
        create.assertIsEnabled().performClick()
        shows("Perras")
        assertEquals("Perras", stored?.name)
        click(R.string.group_write)
        assertTrue(hasOpenedSetup)
    }

    /** UJ-06. */
    @Test
    fun `two people that go out together have the same channel`() {
        open()
        compose.onNodeWithText(text(R.string.group_join)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.group_share)).assertDoesNotExist()
        runBlocking { channels.create("Perras") }
        compose.onNodeWithText(text(R.string.group_share)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.group_join)).performScrollTo().performClick()
        assertEquals(listOf("join", "share", "join"), opened)
    }

    /** RF-PRV-09. */
    @Test
    fun `the user chooses who repeats what the collars say`() {
        runBlocking { channels.create("Perras") }
        open()
        val shared = compose.onNodeWithText(text(R.string.network_shared))
        shared.performScrollTo().assertIsSelected()
        compose
            .onNodeWithText(text(R.string.network_isolated))
            .performScrollTo()
            .performClick()
            .assertIsSelected()
        shared.assertIsNotSelected()
        assertEquals(NetworkMode.ISOLATED, runBlocking { settings.settings.first() }[Defaults.PRV_NETWORK_MODE])
    }

    @Test
    fun `whoever comes from another app keeps the channel of the nodes`() {
        open(isConnected = true)
        shows(text(R.string.group_of_node, "friends"))
        click(R.string.group_use_it)
        shows(text(R.string.group_ready))
        assertEquals(own.key, stored?.key)
    }

    /** SDD §15.2: with the lock of the phone, without pictures, and only while it is on the screen. */
    @Test
    fun `the key is only for the owner of the phone`() {
        val made = runBlocking { (channels.create("Perras") as AppResult.Ok).value }
        val key = Base64.encode(made.key.reveal())
        shadowOf(compose.activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        open()
        compose.onNodeWithText(key).assertDoesNotExist()
        answerLock(Activity.RESULT_CANCELED)
        compose.onNodeWithText(key).assertDoesNotExist()
        answerLock(Activity.RESULT_OK)
        shows(key)
        assertEquals(FLAG_SECURE, compose.activity.window.attributes.flags and FLAG_SECURE)

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithText(key).assertDoesNotExist()
        assertEquals(0, compose.activity.window.attributes.flags and FLAG_SECURE)
    }

    private fun answerLock(result: Int) {
        click(R.string.group_show_key)
        compose.runOnIdle {
            val question = shadowOf(compose.activity).nextStartedActivityForResult
            shadowOf(compose.activity).receiveResult(question.intent, result, null)
        }
    }

    @Test
    fun `a phone without a lock does not show it to anyone`() {
        runBlocking { channels.create("Perras") }
        open()
        click(R.string.group_show_key)
        shows(text(R.string.group_no_lock))
    }

    @Test
    fun `another channel takes its place, but not by mistake`() {
        val first = runBlocking { (channels.create("Perras") as AppResult.Ok).value }
        open()
        compose.onNodeWithText(text(R.string.group_replace)).performScrollTo().performClick()
        click(R.string.group_replace_no)
        compose.onNodeWithText(text(R.string.group_replace)).performScrollTo().performClick()
        click(R.string.group_replace_yes)
        shows(text(R.string.group_replace_warning, "Perras"))
        assertEquals(first, stored)
        write("Perras")
        compose.onNodeWithText(text(R.string.group_create)).performScrollTo().performClick()
        shows(text(R.string.group_ready))
        assertNotEquals(first.key, stored?.key)
    }
}
