package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Telemetry
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

private fun report(
    hour: Int,
    batteryPct: Int,
    node: NodeNum = Samples.NODE,
) = Telemetry(node, Samples.START + hour.hours, batteryPct, voltage = 3.9f)

/** An implementation whose storage needs the nodes to exist must create [Samples.NODE] and node 2 first. */
public val TelemetryRepositoryContract: PortContract<TelemetryRepository> =
    PortContract {
        case("the latest report is the most recent one of each node") { repository ->
            val other = report(hour = 1, batteryPct = 50, node = NodeNum(2))
            listOf(report(0, 90), report(2, 80), report(1, 85), other).forEach { repository.add(it).assertOk() }
            assertEquals(mapOf(Samples.NODE to report(2, 80), NodeNum(2) to other), repository.latest.first())
        }
        case("the history is in order and starts where it is asked") { repository ->
            listOf(report(0, 90), report(2, 80), report(1, 85), report(1, 50, NodeNum(2)))
                .forEach { repository.add(it).assertOk() }
            val history = repository.history(Samples.NODE, since = Samples.START + 1.hours).first()
            assertEquals(listOf(report(1, 85), report(2, 80)), history)
        }
    }
