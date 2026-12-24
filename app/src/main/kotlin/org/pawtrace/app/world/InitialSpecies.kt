package org.pawtrace.app.world

import android.content.Context
import kotlinx.coroutines.flow.first
import org.pawtrace.app.R
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId

/** The species that the app comes with, in the language that the phone has now. */
internal fun initialSpecies(context: Context): List<Species> {
    val resources = context.resources
    val all = resources.obtainTypedArray(R.array.initial_species)
    return try {
        List(all.length()) { index ->
            val (id, name, icon) = resources.getStringArray(all.getResourceId(index, 0))
            Species(SpeciesId(id), name, icon)
        }
    } finally {
        all.recycle()
    }
}

/**
 * Gives an animal something to be. It does so only while the catalogue is empty, so that what the user
 * deletes does not come back.
 */
internal suspend fun SubjectRepository.addMissingSpecies(initial: List<Species>): AppResult<Unit> =
    if (species.first().isEmpty()) saveSpecies(initial) else AppResult.Ok(Unit)
