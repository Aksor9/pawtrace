package org.pawtrace.core.mapui

import android.net.ConnectivityManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** Leaves the phone without any network while a test runs, as in the mountains. */
class AirplaneMode : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val connectivity = instrumentation.targetContext.getSystemService(ConnectivityManager::class.java)

    override fun before() {
        turn(isOn = true)
        val deadline = System.nanoTime() + TIMEOUT_NS
        while (connectivity.activeNetwork != null) {
            check(System.nanoTime() < deadline) { "The phone still has network" }
            Thread.sleep(POLL_MS)
        }
    }

    override fun after() = turn(isOn = false)

    private fun turn(isOn: Boolean) {
        val (network, airplane) = if (isOn) "disable" to "enable" else "enable" to "disable"
        val hasCommand = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val commands =
            if (hasCommand) {
                listOf("cmd connectivity airplane-mode $airplane")
            } else {
                listOf("svc wifi $network", "svc data $network")
            }
        commands.forEach { instrumentation.uiAutomation.executeShellCommand(it).close() }
    }

    private companion object {
        const val TIMEOUT_NS = 30_000_000_000
        const val POLL_MS = 200L
    }
}
