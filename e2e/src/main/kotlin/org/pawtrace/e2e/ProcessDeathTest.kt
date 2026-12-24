package org.pawtrace.e2e

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.e2e.AppUnderTest.Companion.timeUntil
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

/** An outing that goes on although Android kills the app (RNF-REL-02, ADR-005). */
@RunWith(AndroidJUnit4::class)
class ProcessDeathTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = AppUnderTest(instrumentation.uiAutomation)
    private val gateway = RecordedGateway(instrumentation.context.assets.open("walk-2.7.capture"))

    /** An outing in progress, with the phone in the pocket. */
    @Before
    fun setUp() {
        app.reset()
        app.startOuting(RecordedGateway.HOST, gateway.port)
        app.open()
        assertNotNull(timeUntil(START_LIMIT) { gateway.handshakes == 1 }, "The app does not connect")
        assertNotNull(timeUntil(START_LIMIT) { app.isServiceInForeground }, "The service does not start")
        app.leave()
    }

    @After
    fun tearDown() {
        app.reset()
        gateway.close()
    }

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
            assertNotNull(timeUntil(START_LIMIT) { gateway.handshakes == 2 }, "The app does not connect again")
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

        /** An emulator without hardware acceleration is slow, and this is not what the test measures. */
        val START_LIMIT = 90.seconds
        const val FIRST_WITH_TYPES = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    }
}
