package org.pawtrace.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import org.pawtrace.app.tracking.CollarTracking
import javax.inject.Inject

@HiltAndroidApp
class PawTraceApplication : Application() {
    @Inject
    lateinit var tracking: CollarTracking

    override fun onCreate() {
        super.onCreate()
        // Not in a screen: Android can start the process only for the service.
        tracking.start()
    }
}
