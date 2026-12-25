package org.pawtrace.core.domain.sharing

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.preset
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.uuid.Uuid

/** Takes the group of somebody else into this phone, once the user has seen what changes (RF-EXP-04). */
public class GroupImport(
    private val channels: GroupChannels,
    private val settings: SettingsRepository,
    private val subjects: SubjectRepository,
    private val nodes: NodeRepository,
    private val clock: Clock,
) {
    /** It changes nothing. */
    public suspend fun review(content: GroupPackage): AppResult<GroupReview> =
        channels.read().map { channel ->
            val current = settings.settings.first()
            val mode = content.networkMode
            val species = subjects.species.first().map { it.id }
            GroupReview(
                content,
                replacedChannel = channel?.name?.takeIf { channel != content.channel },
                hasChannel = channel == content.channel,
                isNetworkChanged =
                    current[Defaults.PRV_NETWORK_MODE] != mode || current[mode.preset] != content.radioPreset,
                animals = compare(content),
                newSpecies = content.species.filterNot { it.id in species },
            )
        }

    /**
     * Does what the user has seen. The channel goes last: if something fails before, the phone still has the
     * channel of its nodes, and doing it again completes the rest.
     */
    public suspend fun apply(review: GroupReview): AppResult<Unit> {
        val content = review.content
        val species = if (review.newSpecies.isEmpty()) DONE else subjects.saveSpecies(review.newSpecies)
        return review.animals
            .fold(species) { result, animal -> result.flatMap { save(animal) } }
            .flatMap { settings.set(content.networkMode.preset, content.radioPreset) }
            .flatMap { settings.set(Defaults.PRV_NETWORK_MODE, content.networkMode) }
            .flatMap { if (review.hasChannel) DONE else channels.join(content.channel).map { } }
    }

    private suspend fun compare(content: GroupPackage): List<AnimalReview> {
        val animals = content.animals
        val owned = content.collars.associateBy { it.node }
        val known = nodes.collars.first().associateBy { it.node }
        val own = subjects.subjects.first().filterNot { it.archived }
        val collars =
            nodes.assignments
                .first()
                .filter(NodeAssignment::isActive)
                .associate { it.subjectId to it.nodeNum }
        val matches = match(animals, own, collars)
        // Those that somebody else in the group still wears after this.
        val dressed = matches.filterKeys { it.node != null }.values.toSet()
        return animals.map { shared ->
            val current = matches[shared]
            val wearer = own.find { shared.node != null && collars[it.id] == shared.node }
            val collar = owned[shared.node]
            val isNews = collar != null && collar.isNewerThan(known[collar.node])
            AnimalReview(
                shared,
                current,
                current?.let { changes(it, shared, collars[it.id], isNews) }.orEmpty(),
                collar,
                leftWithoutCollar = wearer?.takeIf { it != current && it !in dressed },
            )
        }
    }

    /**
     * Which animals are the same. Two friends can have a dog with the same name, so the name is only good for
     * an animal without a collar, or with one of the group: maybe they have changed them. For the rest, it is
     * the collar.
     */
    private fun match(
        animals: List<SharedAnimal>,
        own: List<Subject>,
        collars: Map<SubjectId, NodeNum>,
    ): Map<SharedAnimal, Subject> {
        val ofTheGroup = animals.mapNotNull { it.node }
        val free = own.toMutableList()
        val matches = mutableMapOf<SharedAnimal, Subject>()
        animals.forEach { shared ->
            free
                .find { subject ->
                    val collar = collars[subject.id]
                    (collar == null || collar in ofTheGroup) && subject.name.equals(shared.name, ignoreCase = true)
                }?.let { matches[shared] = it }
            matches[shared]?.let(free::remove)
        }
        animals.filter { it !in matches && it.node != null }.forEach { shared ->
            free.find { collars[it.id] == shared.node }?.let { matches[shared] = it }
            matches[shared]?.let(free::remove)
        }
        return matches
    }

    private fun changes(
        current: Subject,
        shared: SharedAnimal,
        collar: NodeNum?,
        hasNewOwner: Boolean,
    ): Set<AnimalChange> =
        buildSet {
            if (current.name != shared.name) add(AnimalChange.NAME)
            if (current.speciesId != shared.speciesId) add(AnimalChange.SPECIES)
            if (current.color != shared.color || current.iconKey != shared.iconKey) add(AnimalChange.LOOK)
            if (shared.node != null && shared.node != collar) add(AnimalChange.COLLAR)
            if (hasNewOwner) add(AnimalChange.OWNER)
        }

    private suspend fun save(animal: AnimalReview): AppResult<Unit> {
        if (animal.isEmpty) return DONE
        val subject = animal.toSubject()
        return subjects
            .save(subject)
            .flatMap { animal.newNode?.let { wear(subject.id, it, animal.shared) } ?: DONE }
            .flatMap { animal.collar?.let { nodes.saveCollar(it) } ?: DONE }
    }

    private fun AnimalReview.toSubject(): Subject {
        val base =
            current ?: Subject(
                SubjectId(Uuid.random().toString()),
                shared.name,
                shared.speciesId,
                shared.color,
                shared.iconKey,
            )
        return base.copy(
            name = shared.name,
            speciesId = shared.speciesId,
            color = shared.color,
            iconKey = shared.iconKey,
        )
    }

    /** The phone may not have heard the node yet. Its key is the one that whoever shares it trusts. */
    private suspend fun wear(
        subject: SubjectId,
        node: NodeNum,
        shared: SharedAnimal,
    ): AppResult<Unit> =
        nodes
            .update(Node(node, publicKey = shared.publicKey))
            .flatMap { nodes.assign(subject, node, clock.now()) }

    private companion object {
        val DONE = AppResult.Ok(Unit)
    }
}
