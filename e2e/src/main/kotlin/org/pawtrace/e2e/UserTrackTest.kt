package org.pawtrace.e2e

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.e2e.AppUnderTest.Companion.timeUntil
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.minutes

/** The user walks with the phone in the pocket (RF-EST-04, S12-T02). */
@RunWith(AndroidJUnit4::class)
class UserTrackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val outing = OutingInThePocket(instrumentation)
    private val app get() = outing.app
    private lateinit var gps: MockGps

    @Before
    fun setUp() {
        app.allowMockLocations(instrumentation.context.packageName)
        gps = MockGps(instrumentation.context)
        app.turnScreenOff()
    }

    @After
    fun tearDown() {
        gps.close()
        app.turnScreenOn()
    }

    @Test
    fun withTheScreenOffTheAppStoresWhereTheUserGoes() {
        assertNotNull(timeUntil(WALK_LIMIT) { !app.isScreenOn }, "The screen does not turn off")
        val before = app.storedPlaces
        var latitude = START_LATITUDE
        val walked =
            timeUntil(WALK_LIMIT) {
                latitude += STEP
                gps.moveTo(latitude, LONGITUDE)
                app.storedPlaces >= before + PLACES
            }
        assertNotNull(walked, "The app stored ${app.storedPlaces - before} places")
        assertFalse(app.isScreenOn)
        Log.i("UserTrackTest", "$PLACES places in $walked")
    }

    private companion object {
        /** Every ten seconds there is one. */
        const val PLACES = 5
        val WALK_LIMIT = 2.minutes
        const val START_LATITUDE = 42.6315
        const val LONGITUDE = 0.6577

        /** Some four metres in each look, and there are several looks in a second. */
        const val STEP = 0.00004
    }
}
