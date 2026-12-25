package org.pawtrace.core.domain.search

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.interval.IntervalInputs
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class FoundAnimalsTest {
    private val clock = FakeClock(Samples.START)
    private val mesh = FakeMeshGateway()
    private val settings = InMemorySettingsRepository()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val alerts = InMemoryAlertRepository()
    private val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
    private val scheduler =
        CommandScheduler(
            mesh,
            commands,
            intervals,
            settings,
            clock,
            MaskingLogger(SecretMasker()) {
            },
            DefaultProtocolProfile.value,
            nodePins(),
        )
    private val inputs = IntervalInputs(animals, nodes, InMemoryOutingRepository(positions), settings)
    private val keeper = IntervalKeeper(inputs, intervals, scheduler, commands, mesh, clock)
    private val found =
        FoundAnimals(CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock), keeper, alerts, clock)
    private val luna = Samples.subject("Luna")

    private fun alert(
        id: String,
        subject: SubjectId,
    ) = AlertEvent(
        AlertEventId(id),
        RuleId("leash"),
        Severity.CRITICAL,
        Samples.START,
        subject,
        details = AlertDetails.Distance(700, 300),
    )

    @Test
    fun `its collar slows down and only its alerts are quiet`() =
        runTest {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(luna)
            nodes.update(Node(Samples.NODE))
            nodes.assign(luna.id, Samples.NODE, clock.now())
            alerts.record(alert("1", luna.id))
            alerts.record(alert("2", SubjectId("Nala")))
            keeper.startSearch(Samples.NODE)
            clock.advanceBy(5.minutes)

            assertEquals(AppResult.Ok(Unit), found.markFound(luna.id))
            val state = checkNotNull(intervals.find(Samples.NODE).getOrNull())
            assertEquals(clock.now(), state.expiresAt)
            val quiet = alerts.active.first().associate { it.id.value to it.acknowledgedAt }
            assertEquals(mapOf("1" to clock.now(), "2" to null), quiet)
        }

    @Test
    fun `an animal without a collar can be found too`() =
        runTest {
            alerts.record(alert("1", luna.id))
            assertEquals(AppResult.Ok(Unit), found.markFound(luna.id))
            assertEquals(
                clock.now(),
                alerts.active
                    .first()
                    .single()
                    .acknowledgedAt,
            )
        }
}
