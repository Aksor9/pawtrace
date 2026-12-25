package org.pawtrace.core.testing.contract

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val nala = SubjectId("nala")
private val morning = Outing(OutingId("1"), "Morning", Samples.START, subjects = setOf(nala), notes = "Fog")
private val evening = Outing(OutingId("2"), "Evening", Samples.START + 8.hours)

/** An implementation whose storage needs the subjects to exist must create `nala` and `bimba` first. */
public val OutingRepositoryContract: PortContract<OutingStorage> =
    PortContract {
        case("only one outing can be active") { storage ->
            val repository = storage.outings
            assertNull(repository.active.first())
            repository.start(morning).assertOk()
            assertEquals(morning, repository.active.first())
            repository.start(evening).assertFails(AppError.OutingInProgress)
            assertEquals(listOf(morning), repository.outings.first())
        }
        case("after finishing one another can start") { storage ->
            val repository = storage.outings
            repository.start(morning).assertOk()
            repository.finish(morning.id, Samples.START + 3.hours).assertOk()
            assertNull(repository.active.first())
            repository.start(evening).assertOk()
            val finished = morning.copy(endedAt = Samples.START + 3.hours)
            assertEquals(listOf(evening, finished), repository.outings.first())
        }
        case("only the active outing can be finished") { storage ->
            val repository = storage.outings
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
        case("a gap lasts until the app works again") { storage ->
            val repository = storage.outings
            repository.openGap(morning.id, Samples.START).assertNotFound()
            repository.start(morning).assertOk()
            repository.closeGap(morning.id, Samples.START + 1.hours).assertOk()
            assertEquals(emptyList(), repository.gaps(morning.id).first())

            repository.openGap(morning.id, Samples.START + 1.hours).assertOk()
            // The app died again before it could work.
            repository.openGap(morning.id, Samples.START + 2.hours).assertOk()
            assertEquals(listOf(TrackingGap(Samples.START + 1.hours)), repository.gaps(morning.id).first())
            repository.closeGap(morning.id, Samples.START + 3.hours).assertOk()
            repository.openGap(morning.id, Samples.START + 4.hours).assertOk()
            repository.finish(morning.id, Samples.START + 5.hours).assertOk()
            val gaps =
                listOf(1 to 3, 4 to 5).map { (from, to) ->
                    TrackingGap(Samples.START + from.hours, Samples.START + to.hours)
                }
            assertEquals(gaps, repository.gaps(morning.id).first())
            repository.openGap(morning.id, Samples.START + 6.hours).assertNotFound()
        }
        case("a gap never ends before it starts") { storage ->
            val repository = storage.outings
            repository.start(morning).assertOk()
            repository.openGap(morning.id, Samples.START + 2.hours).assertOk()
            repository.closeGap(morning.id, Samples.START + 1.hours).assertOk()
            val gap = TrackingGap(Samples.START + 2.hours, Samples.START + 2.hours)
            assertEquals(listOf(gap), repository.gaps(morning.id).first())
        }
        case("the active outing remembers its gateway") { storage ->
            val repository = storage.outings
            repository.useGateway(morning.id, GatewayId("pocket")).assertNotFound()
            repository.start(morning.copy(gatewayId = GatewayId("house"))).assertOk()
            assertEquals(GatewayId("house"), repository.active.first()?.gatewayId)
            repository.useGateway(morning.id, GatewayId("pocket")).assertOk()
            assertEquals(GatewayId("pocket"), repository.active.first()?.gatewayId)
            repository.finish(morning.id, Samples.START + 1.hours).assertOk()
            repository.useGateway(morning.id, GatewayId("house")).assertNotFound()
        }
        case("the user can change some things of an outing") { storage ->
            val repository = storage.outings
            repository.edit(morning).assertNotFound()
            repository.start(morning).assertOk()
            val cut = OutingCut(Samples.START + 5.minutes, Samples.START + 2.hours, setOf(nala))
            val changed = morning.copy(name = "Ordesa", notes = "Sun", cut = cut)
            repository.edit(changed.copy(startedAt = Samples.START - 1.hours, subjects = emptySet())).assertOk()
            assertEquals(changed, repository.active.first())
            repository.edit(changed.copy(cut = OutingCut())).assertOk()
            assertEquals(changed.copy(cut = OutingCut()), repository.outings.first().single())
        }
        case("what arrives in an outing is told once") { storage ->
            val fixes = (0..3).map { Samples.fix(it, subject = nala) }
            storage.positions.ingest(fixes[0]).assertOk()
            storage.outings.start(morning).assertOk()
            val seen = Channel<List<Instant>>(Channel.UNLIMITED)
            val arrivals = storage.positions.arrivals(morning.id)
            val reader = backgroundScope.launch { arrivals.collect { all -> seen.send(all.map { it.fixTime }) } }
            assertEquals(listOf(fixes[0].fixTime), seen.receive())
            // The next one is older than the previous one.
            listOf(fixes[3], fixes[1]).forEach {
                storage.positions.ingest(it.copy(outingId = morning.id)).assertOk()
                assertEquals(listOf(it.fixTime), seen.receive())
            }
            reader.cancel()
        }
        case("a new outing takes the positions that its animals already have since it started") { storage ->
            listOf(-1, 0, 1).forEach { storage.positions.ingest(Samples.fix(it, subject = nala)).assertOk() }
            val other = Samples.fix(2, NodeNum(2), SubjectId("bimba"))
            storage.positions.ingest(other).assertOk()
            storage.outings.start(morning).assertOk()
            val own = listOf(0, 1).map { Samples.fix(it, subject = nala).copy(outingId = morning.id) }
            assertEquals(own, storage.positions.ofOuting(morning.id).first())
        }
        case("a position belongs to one outing") { storage ->
            storage.positions.ingest(Samples.fix(1, subject = nala)).assertOk()
            storage.outings.start(morning).assertOk()
            storage.outings.finish(morning.id, Samples.START + 2.minutes).assertOk()
            val next = morning.copy(id = OutingId("3"))
            storage.outings.start(next).assertOk()
            assertEquals(
                1,
                storage.positions
                    .ofOuting(morning.id)
                    .first()
                    .size,
            )
            assertEquals(emptyList(), storage.positions.ofOuting(next.id).first())
        }
        case("an outing can be deleted once") { storage ->
            val repository = storage.outings
            repository.start(morning).assertOk()
            repository.delete(morning.id).assertOk()
            assertEquals(emptyList(), repository.outings.first())
            repository.delete(morning.id).assertNotFound()
        }
    }
