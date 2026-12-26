package org.pawtrace.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.pawtrace.app.alerts.AppAlertIntents
import org.pawtrace.app.language.LanguageSwitch
import org.pawtrace.app.language.inAppLanguage
import org.pawtrace.app.language.savedLanguage
import org.pawtrace.app.navigation.AppNavigation
import org.pawtrace.core.designsystem.component.LocalPhotoLoader
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import javax.inject.Inject

/** The only activity. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    @Inject
    lateinit var photos: FilePhotoLoader

    @Inject
    lateinit var language: LanguageSwitch

    private var firstLanguage = ""

    override fun attachBaseContext(newBase: Context) {
        firstLanguage = newBase.savedLanguage
        super.attachBaseContext(newBase.inAppLanguage())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        // After a rotation it would go back to the same animal.
        if (savedInstanceState == null) follow(intent)
        language.followPhone()
        lifecycleScope.launch {
            language.current.first { it != firstLanguage }
            recreate()
        }
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            PawTraceTheme(state.theme) {
                CompositionLocalProvider(LocalPhotoLoader provides photos) {
                    Surface(Modifier.fillMaxSize()) {
                        AppScreen(state.stage, viewModel::onLeaveDemo) {
                            AfterSetup {
                                AppNavigation(state.mapRequest, viewModel::onMapRequest, viewModel::onMapRequestDone)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    /** A notification can lead to an animal. Coming back later from the recent apps is not touching it again. */
    private fun follow(intent: Intent) {
        val isRepeated = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!isRepeated) AppAlertIntents.mapRequestOf(intent)?.let(viewModel::onMapRequest)
    }
}
