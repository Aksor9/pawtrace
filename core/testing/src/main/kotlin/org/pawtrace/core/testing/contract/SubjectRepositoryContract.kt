package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.SubjectOverrides
import kotlin.test.assertEquals

private val group =
    SubjectGroup(GroupId("pack"), "Pack", setOf(Samples.subject("Nala").id, Samples.subject("Bimba").id))

public val SubjectRepositoryContract: PortContract<SubjectRepository> =
    PortContract {
        case("saves subjects with all their data, sorted by name") { repository ->
            repository.saveSpecies(Samples.DOG).assertOk()
            val nala =
                Samples.subject("Nala").copy(
                    photoUri = "content://photo/1",
                    notes = "Shy",
                    identification = "941000012345678",
                    overrides = SubjectOverrides(leashDistanceM = 500, outingModeEnabled = true),
                    archived = true,
                )
            repository.save(nala).assertOk()
            repository.save(Samples.subject("Bimba")).assertOk()
            assertEquals(listOf(Samples.subject("Bimba"), nala), repository.subjects.first())
        }
        case("saving again replaces the subject") { repository ->
            repository.saveSpecies(Samples.DOG).assertOk()
            repository.save(Samples.subject("Nala", id = "1")).assertOk()
            repository.save(Samples.subject("Kira", id = "1")).assertOk()
            assertEquals(listOf("Kira"), repository.subjects.first().map { it.name })
        }
        case("deleting a subject takes it out of its groups") { repository ->
            repository.saveSpecies(Samples.DOG).assertOk()
            repository.save(Samples.subject("Nala")).assertOk()
            repository.save(Samples.subject("Bimba")).assertOk()
            repository.saveGroup(group).assertOk()
            repository.delete(Samples.subject("Nala").id).assertOk()
            assertEquals(listOf(Samples.subject("Bimba")), repository.subjects.first())
            assertEquals(
                setOf(Samples.subject("Bimba").id),
                repository.groups
                    .first()
                    .single()
                    .members,
            )
        }
        case("groups and species can be deleted") { repository ->
            repository.saveSpecies(Samples.DOG).assertOk()
            repository.saveGroup(group.copy(members = emptySet())).assertOk()
            assertEquals(listOf(Samples.DOG), repository.species.first())
            repository.deleteGroup(group.id).assertOk()
            repository.deleteSpecies(Samples.DOG.id).assertOk()
            assertEquals(emptyList(), repository.groups.first())
            assertEquals(emptyList(), repository.species.first())
        }
        case("deleting what does not exist fails") { repository ->
            repository.delete(Samples.subject("Nala").id).assertNotFound()
            repository.deleteGroup(group.id).assertNotFound()
            repository.deleteSpecies(Samples.DOG.id).assertNotFound()
        }
    }
