package org.pawtrace.core.domain.backup

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.provisioning.CollarCopyJson
import org.pawtrace.core.domain.sharing.nodeOf
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides
import kotlin.time.Instant

/** An animal without its photo. */
@Serializable
internal class SubjectJson(
    val id: String,
    val name: String,
    val species: String,
    val color: String,
    val icon: String,
    val notes: String = "",
    val identification: String = "",
    val isArchived: Boolean = false,
    val own: OverridesJson? = null,
) {
    fun toModel() =
        Subject(
            id = SubjectId(id),
            name = name,
            speciesId = SpeciesId(species),
            color = requireNotNull(ColorArgb.ofHex(color)) { "Wrong colour" },
            iconKey = icon,
            notes = notes,
            identification = identification,
            overrides = own?.toModel() ?: SubjectOverrides(),
            archived = isArchived,
        )

    companion object {
        fun of(subject: Subject) =
            with(subject) {
                SubjectJson(
                    id.value,
                    name,
                    speciesId.value,
                    color.hex,
                    iconKey,
                    notes,
                    identification,
                    archived,
                    overrides.takeIf { it != SubjectOverrides() }?.let(OverridesJson::of),
                )
            }
    }
}

/** The settings that this animal has different. */
@Serializable
internal class OverridesJson(
    val expectedIntervalSec: Int? = null,
    val staleAfterIntervals: Int? = null,
    val lostAfterIntervals: Int? = null,
    val leashDistanceM: Int? = null,
    val lowBatteryPct: Int? = null,
    val isOutingModeEnabled: Boolean? = null,
) {
    fun toModel() =
        SubjectOverrides(
            expectedIntervalSec,
            staleAfterIntervals,
            lostAfterIntervals,
            leashDistanceM,
            lowBatteryPct,
            isOutingModeEnabled,
        )

    companion object {
        fun of(overrides: SubjectOverrides) =
            with(overrides) {
                OverridesJson(
                    expectedIntervalSec,
                    staleAfterIntervals,
                    lostAfterIntervals,
                    leashDistanceM,
                    lowBatteryPct,
                    outingModeEnabled,
                )
            }
    }
}

@Serializable
internal class GroupJson(
    val id: String,
    val name: String,
    val animals: List<String> = emptyList(),
) {
    fun toModel() = SubjectGroup(GroupId(id), name, animals.map(::SubjectId).toSet())

    companion object {
        fun of(group: SubjectGroup) = GroupJson(group.id.value, group.name, group.members.map { it.value })
    }
}

/** The node that an animal wears, with what the app knows about it. */
@Serializable
internal class CollarJson(
    val animal: String,
    val node: String,
    val name: String? = null,
    val shortName: String? = null,
    val model: String? = null,
    val role: String? = null,
    val publicKey: String? = null,
    val firmware: String? = null,
) {
    fun toModel(): Pair<SubjectId, Node> =
        SubjectId(animal) to
            Node(nodeOf(node), name, shortName, model, role, publicKey?.let(::PublicKey), firmware)

    companion object {
        fun of(
            animal: SubjectId,
            node: Node,
        ) = with(node) {
            CollarJson(animal.value, num.userId, longName, shortName, hwModel, role, publicKey?.base64, firmware)
        }
    }
}

/** How a collar was set up (RF-PRV-06). */
@Serializable
internal class CollarCopyEntryJson(
    val node: String,
    val savedAt: String,
    val configuration: CollarCopyJson,
) {
    fun toModel(): CollarCopy = configuration.toModel(nodeOf(node), Instant.parse(savedAt))

    companion object {
        fun of(copy: CollarCopy) =
            CollarCopyEntryJson(copy.node.userId, copy.savedAt.toString(), CollarCopyJson.of(copy))
    }
}
