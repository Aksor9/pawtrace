package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.GroupEntity
import org.pawtrace.core.database.entity.GroupMemberEntity
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectId

internal class RoomSubjectRepository(
    private val database: PawTraceDatabase,
) : SubjectRepository {
    private val dao = database.subjects()
    private val groupDao = database.groups()
    private val speciesDao = database.species()

    override val subjects: Flow<List<Subject>> =
        dao.observeSubjects().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override val groups: Flow<List<SubjectGroup>> =
        groupDao.observeAll().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override val species: Flow<List<Species>> =
        speciesDao.observeAll().distinctUntilChanged().map { all -> all.map { it.toModel() } }

    override suspend fun save(subject: Subject): AppResult<Unit> =
        database.write("save subject") {
            if (speciesDao.exists(subject.speciesId.value)) {
                dao.upsert(subject.toEntity())
                DONE
            } else {
                notFound("species")
            }
        }

    override suspend fun delete(id: SubjectId): AppResult<Unit> =
        database.write("delete subject") { dao.deleteSubject(id.value).orNotFound("subject") }

    override suspend fun saveGroup(group: SubjectGroup): AppResult<Unit> =
        database.write("save group") {
            val members = group.members.map { it.value }
            if (dao.countSubjects(members) == members.size) {
                groupDao.upsert(GroupEntity(group.id.value, group.name))
                groupDao.clearMembers(group.id.value)
                groupDao.insertMembers(members.map { GroupMemberEntity(group.id.value, it) })
                DONE
            } else {
                notFound("subject")
            }
        }

    override suspend fun deleteGroup(id: GroupId): AppResult<Unit> =
        database.write("delete group") { groupDao.delete(id.value).orNotFound("group") }

    override suspend fun saveSpecies(species: List<Species>): AppResult<Unit> =
        database.write("save species") {
            speciesDao.upsert(species.map { it.toEntity() })
            DONE
        }

    override suspend fun deleteSpecies(id: SpeciesId): AppResult<Unit> =
        database.write("delete species") {
            if (speciesDao.isInUse(id.value)) {
                AppResult.Err(AppError.InUse("species"))
            } else {
                speciesDao.delete(id.value).orNotFound("species")
            }
        }
}
