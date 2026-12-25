package org.pawtrace.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.app.world.NoCapture
import org.pawtrace.app.world.NodeSecrets
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.World
import org.pawtrace.app.world.orders
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.settings.ThemeMode
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeHeadingSource
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class AppScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    class Screen : ViewModel() {
        var isOpen = true

        override fun onCleared() {
            isOpen = false
        }
    }

    private var stage by mutableStateOf<Stage>(Stage.Loading)
    private var left = 0
    private val screens = mutableListOf<Screen>()

    private fun inside(
        id: String,
        isSimulated: Boolean,
    ): Stage.Inside {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = PawTraceStorage.openInMemory(context, Dispatchers.IO)
        val gateway = FakeMeshGateway()
        val secrets = NodeSecrets(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
        return Stage.Inside(
            World(
                id = id,
                storage = storage,
                gateway = gateway,
                locations = FakeLocationSource(),
                headings = FakeHeadingSource(),
                capture = NoCapture,
                orders = storage.orders(gateway, InMemorySettingsRepository(), FakeClock(), logger, secrets.pins),
                secrets = secrets,
                isSimulated = isSimulated,
            ),
        )
    }

    private val logger = MaskingLogger(SecretMasker()) {}

    private var theme by mutableStateOf(ThemeMode.LIGHT)

    private fun show() =
        compose.setContent {
            PawTraceTheme(theme) {
                AppScreen(stage, { left++ }) {
                    val screen = viewModel<Screen>()
                    if (screen !in screens) screens += screen
                    Text("Screen")
                }
            }
        }

    @Test
    fun `the banner is there only in the demo`() {
        show()
        stage = inside("collars", isSimulated = false)
        compose.onNodeWithText("Screen").assertIsDisplayed()
        compose.onNodeWithText("Simulated data").assertDoesNotExist()
        stage = inside("demo", isSimulated = true)
        compose.onNodeWithText("Screen").assertIsDisplayed()
        compose.onNodeWithText("Simulated data").assertIsDisplayed()
        compose.onNodeWithText("Leave the demo").performClick()
        assertEquals(1, left)
    }

    @Test
    fun `the icons of the system can be read over the banner and in any theme`() {
        val bars = WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView)

        fun areDark() = compose.runOnIdle { bars.isAppearanceLightStatusBars to bars.isAppearanceLightNavigationBars }

        stage = inside("collars", isSimulated = false)
        show()
        assertEquals(true to true, areDark())
        stage = inside("demo", isSimulated = true)
        assertEquals(false to true, areDark(), "The banner is dark in the light theme")
        theme = ThemeMode.DARK
        assertEquals(true to false, areDark(), "The banner is light in the dark theme")
        stage = inside("collars", isSimulated = false)
        assertEquals(false to false, areDark())
    }

    @Test
    fun `the icons of the system stay as they were when something changes in the phone`() {
        val activity = compose.activity
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        stage = inside("collars", isSimulated = false)
        show()
        compose.waitForIdle()
        stage = inside("demo", isSimulated = true)
        compose.runOnIdle { activity.window.decorView.dispatchConfigurationChanged(activity.resources.configuration) }
        compose.runOnIdle { assertEquals(false, bars.isAppearanceLightStatusBars) }
    }

    @Test
    fun `the screens of a world close with it`() {
        stage = inside("demo", isSimulated = true)
        show()
        compose.waitForIdle()
        stage = inside("collars", isSimulated = false)
        compose.waitForIdle()
        assertEquals(listOf(false, true), screens.map { it.isOpen })
        stage = Stage.Loading
        compose.waitForIdle()
        assertEquals(listOf(false, false), screens.map { it.isOpen })
    }
}
