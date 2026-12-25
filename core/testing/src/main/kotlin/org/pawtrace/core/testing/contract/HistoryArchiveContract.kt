package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.HistoryPage
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val nala = SubjectId("nala")
private val nobody = SubjectId("nobody")
private val walk =
    PastOuting(
        Outing(
            OutingId("1"),
            "Walk",
            Samples.START,
            Samples.START + 3.hours,
            setOf(nala),
            "Fog",
            cut = OutingCut(until = Samples.START + 2.hours, subjects = setOf(nala)),
        ),
        listOf(TrackingGap(Samples.START + 1.hours, Samples.START + 1.hours + 5.minutes)),
    )

private fun fixes(range: IntRange) =
    range.map { minute ->
        Samples
            .fix(minute, subject = nala, packetId = minute.toLong())
            .copy(outingId = walk.outing.id, position = LatLonE7(426_315_000 + minute, 6_577_000), altitudeM = 1_200)
    }

private fun way(range: IntRange) =
    range.map { minute ->
        val location = UserLocation(Samples.PLACE, Samples.START + minute.minutes, accuracyM = 6.0)
        UserTrackPoint(walk.outing.id, location)
    }

private suspend fun HistoryArchive.allPositions(): List<PositionFix> = all(::positions)

private suspend fun HistoryArchive.wholeTrack(): List<UserTrackPoint> = all(::userTrack)

private suspend fun <T> all(read: suspend (Long?) -> AppResult<HistoryPage<T>>): List<T> {
    val all = mutableListOf<T>()
    var next: Long? = null
    do {
        val page = read(next).assertOk()
        all += page.items
        next = page.next
    } while (next != null)
    return all
}

/** An implementation whose storage needs the subjects to exist must create `nala` first, and nobody else. */
public val HistoryArchiveContract: PortContract<HistoryStorage> =
    PortContract {
        case("without history there is nothing") { storage ->
            assertEquals(emptyList(), storage.archive.outings().assertOk())
            assertEquals(emptyList(), storage.archive.allPositions())
            assertEquals(emptyList(), storage.archive.wholeTrack())
        }
        case("what is added comes back the same, in pages") { storage ->
            val archive = storage.archive
            archive.addOutings(listOf(walk)).assertOk()
            archive.addPositions(fixes(0..4)).assertOk()
            archive.addUserTrack(way(0..4)).assertOk()
            assertEquals(listOf(walk), archive.outings().assertOk())
            assertEquals(fixes(0..4), archive.allPositions())
            assertEquals(way(0..4), archive.wholeTrack())
            assertEquals(listOf(walk.outing), storage.outings.outings.first())
            assertEquals(fixes(0..4), storage.positions.ofOuting(walk.outing.id).first())
            assertEquals(way(0..4).map { it.location }, storage.track.ofOuting(walk.outing.id).first())
        }
        case("adding it twice changes nothing") { storage ->
            val archive = storage.archive
            repeat(2) {
                archive.addOutings(listOf(walk)).assertOk()
                archive.addPositions(fixes(0..2)).assertOk()
                archive.addUserTrack(way(0..2)).assertOk()
            }
            val renamed =
                walk.copy(
                    outing = walk.outing.copy(name = "Another"),
                    gaps = emptyList(),
                )
            archive.addOutings(listOf(renamed)).assertOk()
            assertEquals(listOf(walk), archive.outings().assertOk())
            assertEquals(fixes(0..2), archive.allPositions())
            assertEquals(way(0..2), archive.wholeTrack())
        }
        case("what is new joins what was here") { storage ->
            storage.positions.ingest(fixes(5..5).single().copy(outingId = null)).assertOk()
            storage.archive.addPositions(fixes(3..5)).assertOk()
            assertEquals(3, storage.archive.allPositions().size)
            val last = storage.positions.latest.first()[nala]
            assertEquals(Samples.START + 5.minutes, last?.fixTime)
        }
        case("an animal or an outing that does not exist is left out") { storage ->
            val archive = storage.archive
            archive.addOutings(listOf(walk.copy(outing = walk.outing.copy(subjects = setOf(nala, nobody))))).assertOk()
            assertEquals(
                setOf(nala),
                storage.outings.outings
                    .first()
                    .single()
                    .subjects,
            )
            val (first, second) = fixes(0..1)
            archive
                .addPositions(listOf(first.copy(subjectId = nobody), second.copy(outingId = OutingId("lost"))))
                .assertOk()
            val stored = archive.allPositions().single()
            assertEquals(second.copy(outingId = null), stored)
            assertNull(stored.outingId)
            archive.addUserTrack(way(0..0).map { it.copy(outingId = OutingId("lost")) }).assertOk()
            assertEquals(emptyList(), archive.wholeTrack())
        }
        case("the nodes of other people are nobody's history") { storage ->
            storage.positions.ingest(Samples.fix(0, node = NodeNum(9))).assertOk()
            assertEquals(emptyList(), storage.archive.allPositions())
        }
    }
