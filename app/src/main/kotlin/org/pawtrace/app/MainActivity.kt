package org.pawtrace.app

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
import dagger.hilt.android.AndroidEntryPoint
import org.pawtrace.core.designsystem.component.LocalPhotoLoader
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import javax.inject.Inject

/** The only activity. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    @Inject
    lateinit var photos: FilePhotoLoader

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            PawTraceTheme(state.theme) {
                CompositionLocalProvider(LocalPhotoLoader provides photos) {
                    Surface(Modifier.fillMaxSize()) { AppScreen(state.stage, viewModel::onLeaveDemo) }
                }
            }
        }
    }
}
