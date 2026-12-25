package org.pawtrace.feature.subjects.edit

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.domain.subject.DraftProblem
import org.pawtrace.core.domain.subject.SubjectDraft
import org.pawtrace.core.domain.subject.SubjectSetting
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.SubjectId

/** The form of an animal. */
sealed interface EditSubjectUiState {
    data object Loading : EditSubjectUiState

    @Immutable
    data class Form(
        val draft: SubjectDraft,
        /** `null` for a new one. */
        val id: SubjectId?,
        /** There is something that would be lost by leaving. */
        val isChanged: Boolean = false,
        val species: List<Species> = emptyList(),
        /** The global values, which the animal inherits. */
        val global: AppSettings = AppSettings.DEFAULT,
        /** A similar colour, if the chosen one can not be seen well (RF-ANI-06). */
        val betterColor: ColorArgb? = null,
        /** What is missing, once the user has tried to save. */
        val problems: Set<DraftProblem> = emptySet(),
        val error: AppError? = null,
        /** What the animal can wear, the last heard first. */
        val trackers: List<KnownNode> = emptyList(),
        /** It is out of the map and wears nothing until it is restored. */
        val isArchived: Boolean = false,
        /** What a faster collar would cost, while the user decides it. */
        val outingModeCost: FasterCost? = null,
    ) : EditSubjectUiState {
        val isNew: Boolean get() = id == null
        val chosenSpecies: Species? get() = species.find { it.id.value == draft.speciesId }

        val chosenTracker: KnownNode? get() = trackers.find { it.node.num.value == draft.tracker }

        /** The one that it already wears, if its key has changed. */
        val suspectTracker: KnownNode? get() = chosenTracker?.takeIf { it.isSuspect && it.wearer?.id == id }

        /** What the animal uses, and where each value comes from (RF-ANI-03). */
        val settings: EffectiveSubjectSettings
            get() = EffectiveSubjectSettings(draft.overrides(), chosenSpecies, global)
    }
}

sealed interface EditSubjectUiEvent {
    /** Something that the user writes or chooses. */
    sealed interface Change : EditSubjectUiEvent

    data class NameChanged(
        val name: String,
    ) : Change

    data class SpeciesChosen(
        val id: SpeciesId,
    ) : Change

    data class ColorChosen(
        val color: ColorArgb,
    ) : Change

    data class IconChosen(
        val key: String,
    ) : Change

    /** `null` for none. */
    data class TrackerChosen(
        val num: NodeNum?,
    ) : Change

    data class IdentificationChanged(
        val text: String,
    ) : Change

    data class NotesChanged(
        val text: String,
    ) : Change

    data object PhotoRemoved : Change

    /** `null` goes back to the global value. */
    data class SettingChanged(
        val setting: SubjectSetting,
        val value: Int?,
    ) : Change

    /** From the gallery of the phone. */
    data class PhotoPicked(
        val source: String,
    ) : EditSubjectUiEvent

    data object SaveClicked : EditSubjectUiEvent

    /** Before turning it on, the app says what it costs. */
    data class OutingModeSwitched(
        val isOn: Boolean,
    ) : EditSubjectUiEvent

    data class OutingModeAnswered(
        val isYes: Boolean,
    ) : EditSubjectUiEvent

    /** Its collar is still the same one, although its key has changed. */
    data object KeyTrusted : EditSubjectUiEvent

    data object ArchiveConfirmed : EditSubjectUiEvent

    data object RestoreClicked : EditSubjectUiEvent

    /** What failed, once more. */
    data object Retried : EditSubjectUiEvent

    data object DeleteConfirmed : EditSubjectUiEvent
}

sealed interface EditSubjectUiEffect {
    /** There is nothing else to do here. */
    data object Close : EditSubjectUiEffect
}

internal fun SubjectDraft.after(change: EditSubjectUiEvent.Change): SubjectDraft =
    when (change) {
        is EditSubjectUiEvent.NameChanged -> {
            copy(name = change.name)
        }

        is EditSubjectUiEvent.SpeciesChosen -> {
            copy(speciesId = change.id.value)
        }

        is EditSubjectUiEvent.ColorChosen -> {
            copy(color = change.color.value)
        }

        is EditSubjectUiEvent.IconChosen -> {
            copy(iconKey = change.key)
        }

        is EditSubjectUiEvent.TrackerChosen -> {
            copy(tracker = change.num?.value)
        }

        is EditSubjectUiEvent.IdentificationChanged -> {
            copy(identification = change.text)
        }

        is EditSubjectUiEvent.NotesChanged -> {
            copy(notes = change.text)
        }

        is EditSubjectUiEvent.PhotoRemoved -> {
            copy(photoUri = null)
        }

        is EditSubjectUiEvent.SettingChanged -> {
            val others = ownSettings - change.setting
            copy(ownSettings = change.value?.let { others + (change.setting to it) } ?: others)
        }
    }
