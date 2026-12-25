package org.pawtrace.core.domain.backup

import org.pawtrace.core.domain.mesh.KnownPin
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.model.UserTrackPoint
import kotlin.time.Instant

/** What makes another phone work as this one (RF-EXP-03). The photos and the maps stay here, because they are big. */
public data class Backup(
    public val createdAt: Instant,
    /** Only what the user has changed. */
    public val settings: AppSettings = AppSettings.DEFAULT,
    public val species: List<Species> = emptyList(),
    public val animals: List<Subject> = emptyList(),
    public val groups: List<SubjectGroup> = emptyList(),
    /** What each animal wears now. */
    public val collars: Map<SubjectId, Node> = emptyMap(),
    /** Whose the ones of [collars] are. */
    public val owned: List<OwnedCollar> = emptyList(),
    /** How each one was set up, also those that nobody wears now. */
    public val copies: List<CollarCopy> = emptyList(),
    public val gateways: List<Gateway> = emptyList(),
    public val rules: List<AlertRule> = emptyList(),
    public val zones: List<Geofence> = emptyList(),
    public val markers: List<UserMarker> = emptyList(),
    /** Those that the user added. The rest come with the app. */
    public val mapSources: List<MapSource> = emptyList(),
    /** Only with a password. */
    public val secrets: BackupSecrets = BackupSecrets(),
    /** Whether the outings and the positions come after this. */
    public val hasHistory: Boolean = false,
)

public data class BackupSecrets(
    public val channel: GroupChannel? = null,
    public val mapKeys: Map<MapSourceId, Secret> = emptyMap(),
    /** Without them, another phone could not connect to the nodes. */
    public val nodePins: Map<NodeNum, KnownPin> = emptyMap(),
)

/** One of the pieces of the history. */
internal data class HistoryPart(
    /** The first one is 1. */
    val number: Int,
    val outings: List<PastOuting> = emptyList(),
    /** Where the user went. */
    val track: List<UserTrackPoint> = emptyList(),
    val positions: List<PositionFix> = emptyList(),
    /** So that a file that was cut does not look whole. */
    val isLast: Boolean = false,
)

/** A backup that has been read to the end, so that the user can decide. */
public class OpenBackup internal constructor(
    public val content: Backup,
    /** How many of its animals are already in this phone. */
    public val knownAnimals: Int,
    /** The one that this phone has and is going to lose, because it only keeps the key of one. */
    public val replacedChannel: String?,
    public val outings: Int,
    public val positions: Int,
    internal val address: String,
    internal val lines: BackupLines,
)
