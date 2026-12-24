package org.pawtrace.app

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

/**
 * For the tests with `@Config(application = PawTraceApplication::class)`. It ends the work that the application
 * does in the background, which otherwise goes on without an Android around it and fails in another test.
 */
class RealApplication : ExternalResource() {
    override fun after() {
        val scope = ApplicationProvider.getApplicationContext<PawTraceApplication>().scope
        scope.cancel()
        while (!scope.coroutineContext.job.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
    }
}
