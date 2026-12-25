package org.pawtrace.app

import android.app.Application
import android.content.Context
import android.content.res.Resources
import androidx.work.Configuration
import androidx.work.WorkerFactory
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.pawtrace.app.alerts.AlertWatch
import org.pawtrace.app.diagnostics.AppDiagnostics
import org.pawtrace.app.language.LanguageResources
import org.pawtrace.app.language.LanguageSwitch
import org.pawtrace.app.retention.RetentionSchedule
import org.pawtrace.app.tracking.CollarTracking
import org.pawtrace.core.domain.map.MapDownloads
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class PawTraceApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var diagnostics: AppDiagnostics

    @Inject
    lateinit var language: LanguageSwitch

    @Inject
    lateinit var tracking: CollarTracking

    @Inject
    lateinit var alerts: AlertWatch

    @Inject
    lateinit var maps: Provider<MapDownloads>

    @Inject
    lateinit var workers: WorkerFactory

    @Inject
    lateinit var retention: RetentionSchedule

    @Inject
    @AppScope
    lateinit var scope: CoroutineScope

    /** WorkManager asks for it when it starts. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workers).build()

    private var texts: LanguageResources? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        texts = LanguageResources.of(base)
    }

    override fun getResources(): Resources = texts?.current ?: super.getResources()

    override fun onCreate() {
        super.onCreate()
        diagnostics.start()
        language.start()
        // Not in a screen: Android can start the process only for the service.
        tracking.start()
        alerts.start()
        scope.launch { maps.get().recover() }
        scope.launch { retention.start() }
    }
}
