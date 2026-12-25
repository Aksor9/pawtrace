package org.pawtrace.app.alerts

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.pawtrace.app.MainActivity
import org.pawtrace.app.R
import org.pawtrace.app.language.inAppLanguage
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.model.AlertEventId
import javax.inject.Inject

/**
 * A critical alert over the lock screen, if the user wants it (RF-ALR-07). Whoever has the phone can see it, so
 * it says nothing else, and opening the app asks to unlock the phone.
 */
@AndroidEntryPoint
class CriticalAlertActivity : ComponentActivity() {
    @Inject
    lateinit var actions: AlertActions

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(newBase.inAppLanguage())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        coverLockScreen()
        show(intent)
    }

    /** Another alert arrived while this one was on screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent) {
        val id = AppAlertIntents.alertOf(intent)
        if (id == null) finish() else show(id, intent)
    }

    private fun show(
        id: AlertEventId,
        intent: Intent,
    ) {
        setContent {
            PawTraceTheme {
                CriticalAlertScreen(
                    title = intent.getStringExtra(TITLE).orEmpty(),
                    text = intent.getStringExtra(TEXT),
                    onAcknowledge = { lifecycleScope.launch { actions.acknowledge(id) } },
                    onOpen = ::openApp,
                )
            }
        }
        lifecycleScope.launch {
            // The animal came back, or the user answered somewhere else.
            actions.isPending(id).first { !it }
            if (AppAlertIntents.alertOf(this@CriticalAlertActivity.intent) == id) finish()
        }
    }

    private fun openApp() {
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun coverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION") // There is nothing else in Android 8.0.
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    companion object {
        const val TITLE = "title"
        const val TEXT = "text"
    }
}

@Composable
internal fun CriticalAlertScreen(
    title: String,
    text: String?,
    onAcknowledge: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.errorContainer, contentColor = colors.onErrorContainer) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                if (text != null) Text(text, style = MaterialTheme.typography.titleLarge)
            }
            Button(onAcknowledge, Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)) {
                Text(stringResource(R.string.critical_acknowledge))
            }
            OutlinedButton(onOpen, Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT)) {
                Text(stringResource(R.string.critical_open))
            }
        }
    }
}

/** They are pressed with cold hands or gloves (P7). */
private val BUTTON_HEIGHT = 64.dp
