package org.pawtrace.e2e

import android.app.UiAutomation
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** The app as Android sees it, through the same commands that `adb shell` has. */
class AppUnderTest(
    private val automation: UiAutomation,
) {
    val pid: String? get() = shell("pidof $PACKAGE").trim().ifEmpty { null }

    val isServiceInForeground: Boolean
        get() = "isForeground=true" in shell("dumpsys activity services $PACKAGE/.tracking.MeshForegroundService")

    /** The notification that asks the user to open the app again. */
    val asksToResume: Boolean
        get() =
            shell("dumpsys notification --noredact")
                .lines()
                .filter { it.trim().startsWith("NotificationRecord(") }
                .any { "pkg=$PACKAGE " in it && "channel=$WARNING_CHANNEL " in it }

    /** Without data and with every permission that this version of Android has, as after the first start. */
    fun reset() {
        shell("pm clear $PACKAGE")
        for (permission in PERMISSIONS) shell("pm grant $PACKAGE android.permission.$permission")
    }

    /** See `OutingReceiver`, in the debug build of the app. */
    fun startOuting(
        host: String,
        port: Int,
    ) = shell("am broadcast -n $PACKAGE/.debug.OutingReceiver --es host $host --ei port $port")

    fun open() = shell("am start -W -n $PACKAGE/.MainActivity")

    fun leave() = shell("input keyevent HOME")

    fun turnScreenOff() = shell("input keyevent SLEEP")

    fun turnScreenOn() = shell("input keyevent WAKEUP")

    val isScreenOn: Boolean get() = "mWakefulness=Awake" in shell("dumpsys power")

    /** How many places of the user the outing has. */
    val storedPlaces: Int
        get() = shell("am broadcast -n $PACKAGE/.debug.OutingReceiver").substringAfter("result=").trim().toInt()

    /** So that this process can say where the phone is. */
    fun allowMockLocations(packageName: String) = shell("appops set $packageName android:mock_location allow")

    /** Only a debuggable app can be killed like this, and the shell does not complain about the others. */
    fun kill() {
        val dead = pid
        shell("run-as $PACKAGE kill -9 $dead")
        checkNotNull(timeUntil(KILL_LIMIT) { pid != dead }) { "The app is still alive" }
    }

    /** Android also kills the process. */
    fun revoke(permission: String) = shell("pm revoke $PACKAGE android.permission.$permission")

    private fun shell(command: String): String =
        ParcelFileDescriptor
            .AutoCloseInputStream(automation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }

    companion object {
        private const val PACKAGE = "org.pawtrace.app"
        private const val WARNING_CHANNEL = "alerts_warning"
        private val PERMISSIONS =
            listOf(
                "ACCESS_FINE_LOCATION",
                "ACCESS_COARSE_LOCATION",
                "ACCESS_LOCAL_NETWORK",
                "BLUETOOTH_CONNECT",
                "POST_NOTIFICATIONS",
            )
        private val POLL = 200.milliseconds
        private val KILL_LIMIT = 5.seconds

        /** How long [condition] takes to be true, or null if that is more than [limit]. */
        fun timeUntil(
            limit: Duration,
            condition: () -> Boolean,
        ): Duration? {
            val start = TimeSource.Monotonic.markNow()
            var isTrue = condition()
            while (!isTrue && start.elapsedNow() < limit) {
                SystemClock.sleep(POLL.inWholeMilliseconds)
                isTrue = condition()
            }
            return start.elapsedNow().takeIf { isTrue }
        }
    }
}
