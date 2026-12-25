package org.pawtrace.core.designsystem.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.command.CommandWait
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.model.NodeNum
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class CommandTextTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.parse("2026-01-15T14:32:00Z")
    private val time = context.momentText(now, now)
    private val queued =
        CommandRecord(
            CommandRecordId("1"),
            NodeNum(7),
            CommandType.REQUEST_POSITION,
            CommandPriority.USER,
            queuedAt = now,
        )
    private val sent = queued.moveTo(CommandStatus.SENT, now)

    private fun text(
        record: CommandRecord,
        wait: CommandWait? = null,
    ) = context.commandText(CommandReport(record, wait), now)

    @Test
    fun `the budget explains why it waits and for how long`() {
        val wait = CommandWait.Budget(now + 12.seconds + 1.milliseconds, maxPerMinute = 6)
        assertEquals(
            "Waiting 13 s. The app sends at most 6 messages a minute, so as not to fill the radio channel.",
            text(queued, wait),
        )
    }

    @Test
    @Config(qualifiers = "es")
    fun `the budget in Spanish`() {
        val wait = CommandWait.Budget(now - 1.seconds, maxPerMinute = 1)
        assertContains(text(queued, wait), "Esperando 1 s. La app envía como mucho 1 mensaje por minuto")
    }

    @Test
    fun `each status and each wait say something different`() {
        val waits = listOf(null, CommandWait.NoGateway, CommandWait.GatewayBusy, CommandWait.Budget(now, 6))
        val texts =
            waits.map { text(queued, it) } +
                CommandStatus.entries.filter { it > CommandStatus.SENT }.map { text(sent.moveTo(it, now)) } +
                text(sent) + text(queued.moveTo(CommandStatus.EXPIRED, now))
        assertEquals(texts.size, texts.toSet().size, "$texts")
    }

    @Test
    fun `the confirmation of the mesh is not the answer of the collar`() {
        val ring = sent.copy(type = CommandType.RING).moveTo(CommandStatus.ACKNOWLEDGED, now)
        assertEquals("$time · The collar has received it, so it should ring.", text(ring))
        assertContains(text(sent.moveTo(CommandStatus.ACKNOWLEDGED, now)), "Waiting for the position")
    }

    @Test
    fun `only the reasons that help are told`() {
        fun failure(error: AppError?) = text(sent.moveTo(CommandStatus.FAILED, now, error?.code))
        assertContains(failure(AppError.NoPosition), "its GPS does not know where it is")
        assertEquals("$time · The collar could not do it. Try again.", failure(AppError.Refused("BAD_REQUEST")))
        assertEquals(failure(null), failure(AppError.Refused("TOO_LARGE")))
    }
}
