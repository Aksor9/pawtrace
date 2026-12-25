package org.pawtrace.core.domain.subject

import kotlinx.serialization.Serializable
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides

/** What the user has written about an animal, complete or not. It can be kept while the app is not in use. */
@Serializable
public data class SubjectDraft(
    public val name: String = "",
    public val speciesId: String? = null,
    /** As in [ColorArgb]. */
    public val color: Long,
    public val iconKey: String,
    public val photoUri: String? = null,
    public val notes: String = "",
    public val identification: String = "",
    /** The number of the node that it wears, as in [NodeNum]. */
    public val tracker: Long? = null,
    /** Only those that the animal has for itself. */
    public val ownSettings: Map<SubjectSetting, Int> = emptyMap(),
    /** Whether its collar is faster during the outings. `null` for the global setting. */
    public val outingMode: Boolean? = null,
) {
    /** What stops it from being saved, or nothing. */
    public val problems: Set<DraftProblem>
        get() =
            buildSet {
                if (name.isBlank()) add(DraftProblem.NO_NAME)
                if (speciesId == null) add(DraftProblem.NO_SPECIES)
                if (ownSettings.any { (own, value) -> !own.setting.accepts(value) }) add(DraftProblem.WRONG_SETTING)
            }

    /**
     * The animal, without the spaces that surround the texts. If it is [old], it is still archived or not. It is
     * `null` while there are [problems].
     */
    public fun toSubject(
        id: SubjectId,
        old: Subject? = null,
    ): Subject? {
        if (speciesId == null || problems.isNotEmpty()) return null
        return Subject(
            id = id,
            name = name.trim(),
            speciesId = SpeciesId(speciesId),
            color = ColorArgb(color),
            iconKey = iconKey,
            photoUri = photoUri,
            notes = notes.trim(),
            identification = identification.trim(),
            overrides = overrides(),
            archived = old?.archived == true,
        )
    }

    /** Only its own settings. */
    public fun overrides(): SubjectOverrides =
        SubjectSetting.entries.fold(SubjectOverrides(outingModeEnabled = outingMode)) { overrides, own ->
            overrides.with(own, ownSettings[own])
        }

    public companion object {
        public fun of(
            subject: Subject,
            tracker: NodeNum? = null,
        ): SubjectDraft =
            SubjectDraft(
                name = subject.name,
                speciesId = subject.speciesId.value,
                color = subject.color.value,
                iconKey = subject.iconKey,
                photoUri = subject.photoUri,
                notes = subject.notes,
                identification = subject.identification,
                tracker = tracker?.value,
                ownSettings =
                    SubjectSetting.entries
                        .mapNotNull { own -> subject.overrides[own]?.let { own to it } }
                        .toMap(),
                outingMode = subject.overrides.outingModeEnabled,
            )
    }
}

public enum class DraftProblem {
    NO_NAME,
    NO_SPECIES,

    /** Outside what the setting accepts. */
    WRONG_SETTING,
}
