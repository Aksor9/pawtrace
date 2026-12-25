package org.pawtrace.core.model

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class NodeTest {
    private val now = Instant.parse("2026-01-01T10:00:00Z")
    private val known =
        Node(
            NodeNum(10),
            longName = "Collar of Luna",
            shortName = "LUNA",
            hwModel = "TRACKER_T1000_E",
            role = "TRACKER",
            publicKey = PublicKey("a2V5"),
            firmware = "2.7.15",
            lastHeardAt = now,
            lastSnr = 4.5f,
            lastRssi = -98,
            hopsAway = 1,
            batteryPct = 80,
            hidden = true,
        )

    @Test
    fun `what a packet does not say stays`() {
        assertEquals(known, known.updatedWith(Node(known.num)))
        assertEquals(known.copy(batteryPct = 79), known.updatedWith(Node(known.num, batteryPct = 79)))
        assertEquals(known.copy(hidden = false), Node(known.num).updatedWith(known), "Only the user hides a node")
    }

    @Test
    fun `an old packet does not make a node look silent`() {
        assertEquals(now, known.updatedWith(Node(known.num, lastHeardAt = now - 5.minutes)).lastHeardAt)
        assertEquals(now + 1.minutes, known.updatedWith(Node(known.num, lastHeardAt = now + 1.minutes)).lastHeardAt)
    }

    @Test
    fun `a node without a name shows its number`() {
        assertEquals("Collar of Luna", known.displayName)
        assertEquals("LUNA", known.copy(longName = " ").displayName)
        assertEquals("!0000000a", Node(NodeNum(10)).displayName)
    }
}
