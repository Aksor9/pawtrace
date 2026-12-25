package org.pawtrace.core.domain.sharing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.preset
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject

/** Gives the group to somebody else, and understands what they give (UJ-06). */
public class GroupSharing(
    channels: GroupChannels,
    settings: SettingsRepository,
    subjects: SubjectRepository,
    nodes: NodeRepository,
    private val links: ChannelLinks,
    private val dispatchers: DispatcherProvider,
) {
    private val format = GroupPackageFormat()

    /** What this phone would give now, without the archived animals. `null` without a private channel. */
    public val own: Flow<AppResult<GroupPackage?>> =
        combine(
            channels.channel,
            settings.settings,
            combine(subjects.subjects, subjects.species, ::Pair),
            combine(nodes.nodes, nodes.assignments, nodes.collars, ::Collars),
        ) { channel, current, (animals, species), collars ->
            channel.map { group -> group?.let { packageOf(it, current, animals, species, collars) } }
        }

    /** The text of a file or, inside [QrText], of a code. */
    public suspend fun write(
        content: GroupPackage,
        password: String?,
    ): String = withContext(dispatchers.default) { format.write(content, password) }

    /** What a code or a file says, whoever made it. The errors are those of [GroupPackageFormat.read]. */
    public suspend fun read(
        text: String,
        password: String? = null,
    ): AppResult<GroupPackage> =
        withContext(dispatchers.default) { links.read(text) ?: format.read(QrText.read(text) ?: text, password) }

    private fun packageOf(
        channel: GroupChannel,
        settings: AppSettings,
        subjects: List<Subject>,
        species: List<Species>,
        collars: Collars,
    ): GroupPackage {
        val mode = settings[Defaults.PRV_NETWORK_MODE]
        val animals =
            subjects.filterNot { it.archived }.map { subject ->
                val worn = collars.assignments.find { it.isActive && it.subjectId == subject.id }
                val node = collars.nodes.find { it.num == worn?.nodeNum }
                // That of the node only if nobody doubts it.
                val key = worn?.publicKey ?: node?.publicKey
                SharedAnimal(subject.name, subject.speciesId, subject.color, subject.iconKey, worn?.nodeNum, key)
            }
        val used = animals.map { it.speciesId }.toSet()
        val worn = animals.mapNotNull { it.node }
        return GroupPackage(
            channel,
            mode,
            settings[mode.preset],
            species.filter { it.id in used },
            animals,
            collars.owned.filter { it.node in worn },
        )
    }

    private class Collars(
        val nodes: List<Node>,
        val assignments: List<NodeAssignment>,
        val owned: List<OwnedCollar>,
    )
}
