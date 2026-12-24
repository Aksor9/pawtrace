package org.pawtrace.app.navigation

import androidx.compose.runtime.Composable
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.diagnostics.DiagnosticsRoute
import org.pawtrace.feature.gateways.GatewaysRoute
import org.pawtrace.feature.map.MapRoute
import org.pawtrace.feature.subjects.edit.EditSubjectRoute
import org.pawtrace.feature.subjects.list.SubjectsRoute
import org.pawtrace.feature.subjects.species.SpeciesRoute

/** What each feature shows. A test can put something simpler in its place. */
internal class FeatureScreens(
    /** The main screen. It receives what the state of the connection opens, if there is anything. */
    val map: @Composable (onConnectionClick: (() -> Unit)?, onAddSubject: () -> Unit) -> Unit =
        { onConnectionClick, onAddSubject -> MapRoute(onConnectionClick, onAddSubject) },
    val subjects: @Composable (onOpen: (SubjectId?) -> Unit) -> Unit = { SubjectsRoute(it) },
    val editSubject: @Composable (id: SubjectId?, onClose: () -> Unit, onEditSpecies: () -> Unit) -> Unit =
        { id, onClose, onEditSpecies -> EditSubjectRoute(id, onClose, onEditSpecies) },
    val species: @Composable (onBack: () -> Unit) -> Unit = { SpeciesRoute(it) },
    val gateways: @Composable (onBack: () -> Unit) -> Unit = { GatewaysRoute(it) },
    val diagnostics: @Composable (onBack: () -> Unit) -> Unit = { DiagnosticsRoute(it) },
)
