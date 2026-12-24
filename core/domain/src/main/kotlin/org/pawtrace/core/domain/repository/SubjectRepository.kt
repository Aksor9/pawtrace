package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId

/** Animals, their groups and the catalogue of species. Lists are sorted by name. */
public interface SubjectRepository {
    /** Archived subjects included. */
    public val subjects: Flow<List<Subject>>

    public val groups: Flow<List<SubjectGroup>>

    public val species: Flow<List<Species>>

    /**
     * Creates the subject or replaces the one with the same identifier. Fails with [AppError.NotFound] if
     * its species is not in the catalogue.
     */
    public suspend fun save(subject: Subject): AppResult<Unit>

    /**
     * Deletes the subject with its history and takes it out of its groups. To keep the history, archive it
     * (RF-ANI-05). Fails with [AppError.NotFound] if it does not exist.
     */
    public suspend fun delete(id: SubjectId): AppResult<Unit>

    /** Fails with [AppError.NotFound] if one of the members does not exist. */
    public suspend fun saveGroup(group: SubjectGroup): AppResult<Unit>

    public suspend fun deleteGroup(id: GroupId): AppResult<Unit>

    public suspend fun saveSpecies(species: Species): AppResult<Unit> = saveSpecies(listOf(species))

    /** All of them, or none. */
    public suspend fun saveSpecies(species: List<Species>): AppResult<Unit>

    /** Fails with [AppError.InUse] while a subject is of this species. */
    public suspend fun deleteSpecies(id: SpeciesId): AppResult<Unit>
}
