package org.pawtrace.e2e

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.e2e.AppUnderTest.Companion.timeUntil
import org.pawtrace.e2e.OutingInThePocket.Companion.START_LIMIT
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

/** An outing that goes on although Android kills the app (RNF-REL-02, ADR-005). */
@RunWith(AndroidJUnit4::class)
class ProcessDeathTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val outing = OutingInThePocket(instrumentation)
    private val app get() = outing.app

    @Test
    fun afterTheDeathOfTheProcessTheOutingGoesOnOrTheUserKnows() {
        val dead = app.pid
        app.kill()
        val recovery =
            timeUntil(RECOVERY_LIMIT) {
                app.asksToResume || (app.pid !in setOf(null, dead) && app.isServiceInForeground)
            }
        assertNotNull(recovery, "The tracking stopped and the user does not know it")
        Log.i("ProcessDeathTest", "Recovered after $recovery, asking the user: ${app.asksToResume}")
        if (!app.asksToResume) {
            assertNotNull(timeUntil(START_LIMIT) { outing.gateway.handshakes == 2 }, "The app does not connect again")
        }
    }

    @Test
    fun withoutPermissionTheUserKnowsThatTheTrackingStopped() {
        assumeTrue("Before Android 14 the service needs no permission", Build.VERSION.SDK_INT >= FIRST_WITH_TYPES)
        app.revoke("BLUETOOTH_CONNECT")
        assertNotNull(timeUntil(START_LIMIT) { app.asksToResume }, "The user does not know it")
    }

    private companion object {
        /** Of the acceptance criteria of S4-T04. */
        val RECOVERY_LIMIT = 10.seconds
        const val FIRST_WITH_TYPES = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    }
}
