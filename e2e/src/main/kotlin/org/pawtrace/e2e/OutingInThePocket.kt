package org.pawtrace.e2e

import android.app.Instrumentation
import org.junit.rules.ExternalResource
import org.pawtrace.e2e.AppUnderTest.Companion.timeUntil
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

/** An outing in progress in a new app, connected to a gateway, with the phone in the pocket. */
class OutingInThePocket(
    private val instrumentation: Instrumentation,
) : ExternalResource() {
    val app = AppUnderTest(instrumentation.uiAutomation)
    lateinit var gateway: RecordedGateway
        private set

    override fun before() {
        gateway = RecordedGateway(instrumentation.context.assets.open("walk-2.7.capture"))
        app.reset()
        app.startOuting(RecordedGateway.HOST, gateway.port)
        app.open()
        assertNotNull(timeUntil(START_LIMIT) { gateway.handshakes == 1 }, "The app does not connect")
        assertNotNull(timeUntil(START_LIMIT) { app.isServiceInForeground }, "The service does not start")
        app.leave()
    }

    override fun after() {
        app.reset()
        gateway.close()
    }

    companion object {
        /** An emulator without hardware acceleration is slow, and this is not what the tests measure. */
        val START_LIMIT = 90.seconds
    }
}
