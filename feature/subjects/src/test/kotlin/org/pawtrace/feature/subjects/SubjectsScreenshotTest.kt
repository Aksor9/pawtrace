package org.pawtrace.feature.subjects

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.designsystem.theme.SubjectColorCheck
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.subject.DraftProblem
import org.pawtrace.core.domain.subject.SubjectDraft
import org.pawtrace.core.domain.subject.SubjectSetting
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.feature.subjects.archive.ArchiveScreen
import org.pawtrace.feature.subjects.archive.ArchiveUiState
import org.pawtrace.feature.subjects.edit.EditSubjectActions
import org.pawtrace.feature.subjects.edit.EditSubjectScreen
import org.pawtrace.feature.subjects.edit.EditSubjectUiState
import org.pawtrace.feature.subjects.edit.SettingsSection
import org.pawtrace.feature.subjects.groups.GroupsScreen
import org.pawtrace.feature.subjects.groups.GroupsUiState
import org.pawtrace.feature.subjects.list.SubjectsLinks
import org.pawtrace.feature.subjects.list.SubjectsScreen
import org.pawtrace.feature.subjects.list.SubjectsUiState
import org.pawtrace.feature.subjects.species.SpeciesScreen
import org.pawtrace.feature.subjects.species.SpeciesUiState

class SubjectsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val species = listOf(Animals.dog, Animals.horse)
    private val collar = KnownNode(Node(NodeNum(1), longName = "Collar 1"), Animals.nala)
    private val pale = ColorArgb(0xFFFF_E082)

    private val links = SubjectsLinks({}, {}, {}, {})
    private val groups =
        listOf(
            SubjectGroup(GroupId("pack"), "Pack", setOf(Animals.nala.id, Animals.bimba.id)),
            SubjectGroup(GroupId("herd"), "Herd"),
        )

    private fun captureList(
        name: String,
        state: SubjectsUiState,
    ) = capture(name) { SubjectsScreen(state, {}, links, Modifier.height(640.dp)) }

    private fun captureForm(
        name: String,
        state: EditSubjectUiState,
    ) = capture(name) { EditSubjectScreen(state, EditSubjectActions({}, {}, {}, {}), Modifier.height(1150.dp)) }

    @Test
    fun loading() = captureList("loading", SubjectsUiState())

    /** One over the other: they are almost empty. */
    @Test
    fun loadingOthers() =
        capture("loading-others") {
            Column {
                val each = Modifier.height(320.dp)
                GroupsScreen(GroupsUiState(), {}, {}, {}, each)
                ArchiveScreen(ArchiveUiState(), {}, {}, each)
                EditSubjectScreen(EditSubjectUiState.Loading, EditSubjectActions({}, {}, {}, {}), each)
                SpeciesScreen(SpeciesUiState(), {}, {}, {}, each)
            }
        }

    @Test
    fun groupsEmpty() =
        capture("groups-empty") { GroupsScreen(GroupsUiState(isLoading = false), {}, {}, {}, Modifier.height(480.dp)) }

    @Test
    fun empty() = captureList("empty", SubjectsUiState(isLoading = false))

    @Test
    fun content() = captureList("content", SubjectsUiState(isLoading = false, Animals.statuses))

    @Test
    fun contentGroup() {
        val state = SubjectsUiState(isLoading = false, Animals.statuses.take(1), groups, groups.first().id)
        captureList("content-group", state)
    }

    @Test
    fun groups() {
        val state = GroupsUiState(isLoading = false, groups, listOf(Animals.bimba, Animals.nala))
        capture("groups") { GroupsScreen(state, {}, {}, {}, Modifier.height(560.dp)) }
    }

    @Test
    fun groupsError() {
        val state = GroupsUiState(isLoading = false, error = AppError.Storage(""))
        capture("groups-error") { GroupsScreen(state, {}, {}, {}, Modifier.height(640.dp)) }
    }

    @Test
    fun archive() {
        val state = ArchiveUiState(isLoading = false, listOf(Animals.kira))
        capture("archive") { ArchiveScreen(state, {}, {}, Modifier.height(400.dp)) }
    }

    @Test
    fun archiveEmpty() =
        capture("archive-empty") {
            ArchiveScreen(ArchiveUiState(isLoading = false), {}, {}, Modifier.height(400.dp))
        }

    @Test
    fun formArchived() {
        val draft = SubjectDraft.of(Animals.kira)
        captureForm("form-archived", EditSubjectUiState.Form(draft, Animals.kira.id, isArchived = true))
    }

    @Test
    fun form() {
        val settings = mapOf(SubjectSetting.LEASH_DISTANCE to 500, SubjectSetting.EXPECTED_INTERVAL to 45)
        val draft =
            SubjectDraft
                .of(Animals.nala)
                .copy(
                    tracker = collar.node.num.value,
                    ownSettings = settings,
                    identification = "941000012345678",
                    iconKey = "dog",
                )
        captureForm(
            "form",
            EditSubjectUiState.Form(draft, Animals.nala.id, species = species, trackers = listOf(collar)),
        )
    }

    @Test
    fun formSettings() {
        val draft = SubjectDraft.of(Animals.nala).copy(outingMode = true)
        capture("form-settings") {
            SettingsSection(EditSubjectUiState.Form(draft, Animals.nala.id), EditSubjectActions({}, {}, {}, {}))
        }
    }

    @Test
    fun formNewKey() {
        val draft = SubjectDraft.of(Animals.nala).copy(tracker = collar.node.num.value)
        val trackers = listOf(collar.copy(isSuspect = true))
        captureForm("form-new-key", EditSubjectUiState.Form(draft, Animals.nala.id, trackers = trackers))
    }

    @Test
    fun formError() {
        val draft = SubjectDraft.of(Animals.nala).copy(name = "", speciesId = null, color = pale.value)
        captureForm(
            "form-error",
            EditSubjectUiState.Form(
                draft,
                id = null,
                species = species,
                betterColor = SubjectColorCheck.similarTo(pale),
                problems = DraftProblem.entries.toSet(),
                error = AppError.PictureUnreadable,
            ),
        )
    }

    @Test
    fun species() {
        val state = SpeciesUiState(isLoading = false, species, globalMaxSpeedKmh = 50, AppError.InUse("species"))
        capture("species") { SpeciesScreen(state, {}, {}, {}, Modifier.height(560.dp)) }
    }
}
