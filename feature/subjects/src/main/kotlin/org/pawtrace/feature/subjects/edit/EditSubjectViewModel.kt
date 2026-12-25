package org.pawtrace.feature.subjects.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.SubjectColorCheck
import org.pawtrace.core.designsystem.theme.SubjectPalette
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.outing.ownOutingMode
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.subject.SubjectDraft
import org.pawtrace.core.domain.subject.SubjectEditor
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import kotlin.uuid.Uuid

/**
 * Edits one animal (RF-ANI-01). What the user writes survives the death of the process, because the photo
 * and the species are chosen on other screens, and Android can close the app meanwhile.
 */
@HiltViewModel(assistedFactory = EditSubjectViewModel.Factory::class)
class EditSubjectViewModel
    @AssistedInject
    constructor(
        @Assisted private val animal: AnimalToEdit,
        private val saved: SavedStateHandle,
        private val subjects: SubjectRepository,
        private val editor: SubjectEditor,
        private val outingMode: OutingMode,
        directory: NodeDirectory,
        settings: SettingsRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(animal: AnimalToEdit): EditSubjectViewModel
        }

        private val work = MutableStateFlow<Work?>(null)
        private val closing = Channel<EditSubjectUiEffect>(Channel.CONFLATED)
        private var failed: (suspend () -> AppResult<*>)? = null
        val effects: Flow<EditSubjectUiEffect> = closing.receiveAsFlow()

        val state: StateFlow<EditSubjectUiState> =
            combine(work, subjects.species, settings.settings, directory.nodes) { work, species, global, nodes ->
                if (work == null) return@combine EditSubjectUiState.Loading
                val color = ColorArgb(work.draft.color)
                EditSubjectUiState.Form(
                    draft = work.draft,
                    id = work.old?.id,
                    isChanged = work.draft != work.start,
                    species = species,
                    global = global,
                    betterColor = SubjectColorCheck.similarTo(color).takeIf { it != color },
                    problems = if (work.hasTriedToSave) work.draft.problems else emptySet(),
                    error = work.error,
                    trackers = nodes.trackersFor(work.draft),
                    isArchived = work.old?.archived == true,
                    outingModeCost = work.outingModeCost,
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, EditSubjectUiState.Loading)

        init {
            viewModelScope.launch {
                val all = subjects.subjects.first()
                val old = all.find { it.id == animal.id }
                val start =
                    if (old == null) {
                        newDraft(all).copy(tracker = animal.collar?.value)
                    } else {
                        SubjectDraft.of(old, editor.trackerOf(old.id))
                    }
                when {
                    // The app was closed on this screen, and that animal belonged to a demo that is over.
                    animal.id != null && old == null -> closing.send(EditSubjectUiEffect.Close)

                    else -> work.value = Work(old, start, saved.draft ?: start)
                }
            }
        }

        fun onEvent(event: EditSubjectUiEvent) {
            when (event) {
                is EditSubjectUiEvent.Change -> {
                    change { it.after(event) }
                }

                is EditSubjectUiEvent.PhotoPicked -> {
                    copyPhoto(event.source)
                }

                is EditSubjectUiEvent.SaveClicked -> {
                    store {
                        editor.save(
                            it,
                            work.value
                                ?.draft
                                ?.tracker
                                ?.let(::NodeNum),
                        )
                    }
                }

                is EditSubjectUiEvent.OutingModeSwitched -> {
                    if (event.isOn) explainOutingMode() else useOutingMode(isOn = false)
                }

                is EditSubjectUiEvent.OutingModeAnswered -> {
                    work.update { it?.copy(outingModeCost = null) }
                    if (event.isYes) useOutingMode(isOn = true)
                }

                is EditSubjectUiEvent.KeyTrusted -> {
                    trustTracker()
                }

                is EditSubjectUiEvent.ArchiveConfirmed -> {
                    store(editor::archive)
                }

                is EditSubjectUiEvent.RestoreClicked -> {
                    store(editor::restore)
                }

                is EditSubjectUiEvent.DeleteConfirmed -> {
                    delete()
                }

                is EditSubjectUiEvent.Retried -> {
                    failed?.let(::attempt)
                }
            }
        }

        private fun change(edit: (SubjectDraft) -> SubjectDraft) {
            work.update { it?.copy(draft = edit(it.draft), error = null) }
            saved.draft = work.value?.draft
        }

        private fun copyPhoto(source: String) =
            attempt {
                editor.addPhoto(source).also { copy ->
                    if (copy is AppResult.Ok) change { it.copy(photoUri = copy.value) }
                }
            }

        private fun explainOutingMode() {
            val collar =
                work.value
                    ?.draft
                    ?.tracker
                    ?.let(::NodeNum)
            attempt {
                outingMode.costWith(collar).also { cost ->
                    if (cost is AppResult.Ok) work.update { it?.copy(outingModeCost = cost.value) }
                }
            }
        }

        private fun useOutingMode(isOn: Boolean) {
            val global = (state.value as? EditSubjectUiState.Form)?.global ?: return
            change { it.copy(outingMode = global.ownOutingMode(isOn)) }
        }

        /** With what the user has written, also when the animal is archived or restored. */
        private fun store(action: suspend (Subject) -> AppResult<Unit>) {
            work.update { it?.copy(hasTriedToSave = true) }
            val current = work.value ?: return
            val new = current.old?.id ?: SubjectId(Uuid.random().toString())
            val subject = current.draft.toSubject(new, current.old) ?: return
            finish { action(subject) }
        }

        /** At once, because the positions of the animal are waiting. */
        private fun trustTracker() {
            val tracker = work.value?.start?.tracker ?: return
            attempt { editor.trustTracker(NodeNum(tracker)) }
        }

        private fun delete() {
            val old = work.value?.old ?: return
            finish { editor.delete(old.id) }
        }

        private fun finish(action: suspend () -> AppResult<Unit>) =
            attempt { action().also { if (it is AppResult.Ok) closing.send(EditSubjectUiEffect.Close) } }

        /** One thing at a time, so that touching twice does not save two animals. */
        private fun attempt(action: suspend () -> AppResult<*>) {
            if (work.value?.isBusy != false) return
            work.update { it?.copy(isBusy = true, error = null) }
            viewModelScope.launch {
                val result = action()
                failed = action.takeIf { result is AppResult.Err }
                work.update { it?.copy(isBusy = false, error = (result as? AppResult.Err)?.error) }
            }
        }

        private data class Work(
            val old: Subject?,
            val start: SubjectDraft,
            val draft: SubjectDraft,
            val hasTriedToSave: Boolean = false,
            val isBusy: Boolean = false,
            val error: AppError? = null,
            val outingModeCost: FasterCost? = null,
        )
    }

/** A hidden node is not offered, unless the animal already wears it. */
private fun List<KnownNode>.trackersFor(draft: SubjectDraft): List<KnownNode> =
    filter { !it.node.hidden || it.node.num.value == draft.tracker }.sortedByDescending { it.node.lastHeardAt }

/** The colour that fewer animals have, and the species that more of them are. */
private fun newDraft(others: List<Subject>): SubjectDraft {
    val current = others.filterNot { it.archived }
    val color = SubjectPalette.minBy { color -> current.count { it.color == color } }
    val species =
        others
            .groupingBy { it.speciesId }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
    return SubjectDraft(speciesId = species?.value, color = color.value, iconKey = SubjectIcons.INITIAL)
}

private const val DRAFT = "draft"

private var SavedStateHandle.draft: SubjectDraft?
    get() = get<String>(DRAFT)?.let { Json.decodeFromString<SubjectDraft>(it) }
    set(value) = set(DRAFT, value?.let { Json.encodeToString(it) })
