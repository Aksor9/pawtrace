package org.pawtrace.feature.subjects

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
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.feature.subjects.edit.EditSubjectActions
import org.pawtrace.feature.subjects.edit.EditSubjectScreen
import org.pawtrace.feature.subjects.edit.EditSubjectUiState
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

    private fun captureList(
        name: String,
        state: SubjectsUiState,
    ) = capture(name) { SubjectsScreen(state, {}, {}, Modifier.height(640.dp)) }

    private fun captureForm(
        name: String,
        state: EditSubjectUiState,
    ) = capture(name) { EditSubjectScreen(state, EditSubjectActions({}, {}, {}, {}), Modifier.height(1150.dp)) }

    @Test
    fun loading() = captureList("loading", SubjectsUiState())

    @Test
    fun empty() = captureList("empty", SubjectsUiState(isLoading = false))

    @Test
    fun content() = captureList("content", SubjectsUiState(isLoading = false, Animals.statuses))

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
