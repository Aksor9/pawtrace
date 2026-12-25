package org.pawtrace.core.designsystem.component

import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.domain.mesh.NearbyGateway

/** What the user can do with a search for nodes. */
class SearchActions(
    val onStart: () -> Unit,
    val onStop: () -> Unit,
    /** To do what an error suggests. */
    val onSolve: (SuggestedAction) -> Unit,
    /** With a name for the screen, because some nodes do not say theirs. */
    val onChoose: (node: NearbyGateway, name: String) -> Unit,
)
