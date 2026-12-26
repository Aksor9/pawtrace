package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.interval.IntervalInputs
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.search.FasterCosts
import org.pawtrace.core.domain.search.SearchAssistant
import org.pawtrace.core.domain.search.SearchMode
import org.pawtrace.core.domain.tracking.AnimalRecords

/** The real search and outing modes over the fakes, for the tests of what uses them. Nobody sends their commands. */
public class SearchBench(
    subjects: SubjectRepository,
    nodes: NodeRepository,
    positions: PositionRepository,
    mesh: MeshGateway,
    settings: SettingsRepository,
    clock: Clock,
) {
    public val intervals: InMemoryIntervalRepository = InMemoryIntervalRepository()
    public val commands: InMemoryCommandRepository = InMemoryCommandRepository()
    public val telemetry: InMemoryTelemetryRepository = InMemoryTelemetryRepository()
    public val animals: AnimalRecords = AnimalRecords(subjects, nodes, positions, intervals, settings)
    public val scheduler: CommandScheduler =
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
    public val keeper: IntervalKeeper =
        IntervalKeeper(
            IntervalInputs(animals, nodes, InMemoryOutingRepository(), settings),
            intervals,
            scheduler,
            commands,
            mesh,
            clock,
        )
    public val mode: SearchMode = SearchMode(animals, keeper)
    public val costs: FasterCosts =
        FasterCosts(animals, telemetry, mesh, JsonHardwareRegistry(), DefaultProtocolProfile.value, settings, clock)
    public val assistant: SearchAssistant = SearchAssistant(mode, costs, settings)
    public val outingMode: OutingMode = OutingMode(subjects, nodes, keeper, costs, settings)
}
