package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId

public class InMemorySubjectRepository : SubjectRepository {
    private val subjectsById = MutableStateFlow(emptyMap<SubjectId, Subject>())
    private val groupsById = MutableStateFlow(emptyMap<GroupId, SubjectGroup>())
    private val speciesById = MutableStateFlow(emptyMap<SpeciesId, Species>())

    override val subjects: Flow<List<Subject>> = subjectsById.map { all -> all.values.sortedBy { it.name } }

    override val groups: Flow<List<SubjectGroup>> = groupsById.map { all -> all.values.sortedBy { it.name } }

    override val species: Flow<List<Species>> = speciesById.map { all -> all.values.sortedBy { it.name } }

    override suspend fun save(subject: Subject): AppResult<Unit> =
        if (subject.speciesId in speciesById.value) {
            subjectsById.put(subject.id, subject)
        } else {
            AppResult.Err(AppError.NotFound("species"))
        }

    override suspend fun delete(id: SubjectId): AppResult<Unit> =
        subjectsById.delete(id, "subject").map {
            groupsById.update { all -> all.mapValues { (_, group) -> group.copy(members = group.members - id) } }
        }

    override suspend fun saveGroup(group: SubjectGroup): AppResult<Unit> =
        if (subjectsById.value.keys.containsAll(group.members)) {
            groupsById.put(group.id, group)
        } else {
            AppResult.Err(AppError.NotFound("subject"))
        }

    override suspend fun deleteGroup(id: GroupId): AppResult<Unit> = groupsById.delete(id, "group")

    override suspend fun saveSpecies(species: List<Species>): AppResult<Unit> {
        speciesById.update { all -> all + species.associateBy { it.id } }
        return AppResult.Ok(Unit)
    }

    override suspend fun deleteSpecies(id: SpeciesId): AppResult<Unit> =
        if (subjectsById.value.values.any { it.speciesId == id }) {
            AppResult.Err(AppError.InUse("species"))
        } else {
            speciesById.delete(id, "species")
        }
}
