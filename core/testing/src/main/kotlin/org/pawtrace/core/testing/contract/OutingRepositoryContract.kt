package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

private val morning =
    Outing(OutingId("1"), "Morning", Samples.START, subjects = setOf(SubjectId("nala")), notes = "Fog")
private val evening = Outing(OutingId("2"), "Evening", Samples.START + 8.hours)

/** An implementation whose storage needs the subjects to exist must create `nala` first. */
public val OutingRepositoryContract: PortContract<OutingRepository> =
    PortContract {
        case("only one outing can be active") { repository ->
            assertNull(repository.active.first())
            repository.start(morning).assertOk()
            assertEquals(morning, repository.active.first())
            repository.start(evening).assertFails(AppError.OutingInProgress)
            assertEquals(listOf(morning), repository.outings.first())
        }
        case("after finishing one another can start") { repository ->
            repository.start(morning).assertOk()
            repository.finish(morning.id, Samples.START + 3.hours).assertOk()
            assertNull(repository.active.first())
            repository.start(evening).assertOk()
            val finished = morning.copy(endedAt = Samples.START + 3.hours)
            assertEquals(listOf(evening, finished), repository.outings.first())
        }
        case("only the active outing can be finished") { repository ->
            repository.finish(morning.id, Samples.START + 1.hours).assertNotFound()
            repository.start(morning).assertOk()
            repository.finish(morning.id, Samples.START + 3.hours).assertOk()
            repository.finish(morning.id, Samples.START + 4.hours).assertNotFound()
            assertEquals(
                Samples.START + 3.hours,
                repository.outings
                    .first()
                    .single()
                    .endedAt,
            )
        }
        case("an outing can be deleted once") { repository ->
            repository.start(morning).assertOk()
            repository.delete(morning.id).assertOk()
            assertEquals(emptyList(), repository.outings.first())
            repository.delete(morning.id).assertNotFound()
        }
    }
