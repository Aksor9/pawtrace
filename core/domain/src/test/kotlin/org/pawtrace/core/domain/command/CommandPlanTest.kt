package org.pawtrace.core.domain.command

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CommandPlanTest {
    private val now = Samples.START

    private val free =
        SendingConditions(
            isConnected = true,
            busyUntil = null,
            sentAt = emptyList(),
            maxPerMinute = 3,
            timeout = 60.seconds,
        )

    private fun command(
        id: String,
        queuedAt: Instant = now,
        priority: CommandPriority = CommandPriority.USER,
    ) = CommandRecord(CommandRecordId(id), Samples.NODE, CommandType.RING, priority, queuedAt)

    private fun CommandPlan.waits() = waits.mapKeys { it.key.value }

    @Test
    fun `the search goes first, and then the oldest one`() {
        val queue =
            listOf(
                command("template", now - 9.seconds, CommandPriority.CONFIGURATION),
                command("new", now - 1.seconds),
                command("old", now - 5.seconds),
                command("search", now, CommandPriority.SEARCH),
            )
        val plan = queue.plan(free, now)
        assertEquals("search", plan.next?.id?.value)
        assertEquals(setOf("old", "new", "template"), plan.waits().keys)
        assertEquals(setOf<CommandWait>(CommandWait.Turn), plan.waits.values.toSet())
        assertEquals(
            "old",
            queue
                .dropLast(1)
                .plan(free, now)
                .next
                ?.id
                ?.value,
        )
    }

    @Test
    fun `the budget says until when it does not send more`() {
        val sentAt = listOf(5, 20, 40, 50).map { now - it.seconds }
        val plan = listOf(command("1")).plan(free.copy(sentAt = sentAt), now)
        assertNull(plan.next)
        // The third one from the end is the one that gives back its token.
        assertEquals(CommandWait.Budget(until = now + 20.seconds, maxPerMinute = 3), plan.waits()["1"])
        assertEquals(now + 20.seconds, plan.lookAgainAt)
        val later = listOf(command("1")).plan(free.copy(sentAt = sentAt), now + 20.seconds)
        assertEquals("1", later.next?.id?.value)
    }

    @Test
    fun `a change of the intervals waits until there is room for its two packets`() {
        val change = listOf(command("1").copy(type = CommandType.CHANGE_INTERVALS))
        val sentAt = listOf(5, 20).map { now - it.seconds }
        val budget = CommandWait.Budget(until = now + 40.seconds, maxPerMinute = 3)
        assertEquals(budget, change.plan(free.copy(sentAt = sentAt), now).waits()["1"])
        assertEquals(
            "1",
            change
                .plan(free.copy(sentAt = sentAt.take(1)), now)
                .next
                ?.id
                ?.value,
        )
        // Otherwise it would never go.
        val small = free.copy(maxPerMinute = 1)
        assertEquals(
            "1",
            change
                .plan(small, now)
                .next
                ?.id
                ?.value,
        )
        assertNull(change.plan(small.copy(sentAt = sentAt), now).next)
    }

    @Test
    fun `with the clock changed back, the past does not block anything`() {
        val sentAt = List(3) { now + 10.minutes }
        assertEquals(
            "1",
            listOf(command("1"))
                .plan(free.copy(sentAt = sentAt), now)
                .next
                ?.id
                ?.value,
        )
    }

    @Test
    fun `without a gateway, or if it is full, nothing leaves`() {
        val queue = listOf(command("1"))
        val away = queue.plan(free.copy(isConnected = false), now)
        assertEquals(null to CommandWait.NoGateway, away.next to away.waits()["1"])
        val full = queue.plan(free.copy(busyUntil = now + 9.seconds), now)
        assertEquals(null to CommandWait.GatewayBusy, full.next to full.waits()["1"])
        assertEquals(now + 9.seconds, full.lookAgainAt)
        assertEquals(
            "1",
            queue
                .plan(free.copy(busyUntil = now), now)
                .next
                ?.id
                ?.value,
        )
    }

    @Test
    fun `everything has a limit, in the queue and on its way`() {
        val sent = command("sent", now - 90.seconds).moveTo(CommandStatus.SENT, now - 30.seconds)
        val queue = listOf(command("old", now - 60.seconds), sent, command("new"))
        val plan = queue.plan(free, now)
        assertEquals(listOf("old"), plan.expired.map { it.id.value })
        assertEquals("new", plan.next?.id?.value)
        assertEquals(now + 30.seconds, plan.lookAgainAt)
        assertEquals(listOf("sent"), listOf(sent).plan(free, now + 30.seconds).expired.map { it.id.value })
    }

    @Test
    fun `with nothing to do, it does not look again`() {
        assertEquals(CommandPlan(null, emptyMap(), emptyList(), null), emptyList<CommandRecord>().plan(free, now))
    }
}
