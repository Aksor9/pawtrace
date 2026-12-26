package org.pawtrace.core.domain.backup

import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository

/** Everything that a backup reads and writes. */
public class BackupStores(
    internal val animals: AnimalStores,
    internal val gateways: GatewayRepository,
    internal val alerts: AlertRepository,
    internal val places: PlaceRepository,
    internal val maps: MapStores,
    internal val channels: GroupChannels,
    internal val settings: SettingsRepository,
)

public class AnimalStores(
    internal val subjects: SubjectRepository,
    internal val nodes: NodeRepository,
    internal val copies: CollarCopyRepository,
    internal val history: HistoryArchive,
    internal val pins: NodePins,
)

public class MapStores(
    internal val sources: MapSourceRegistry,
    internal val keys: MapKeys,
)
