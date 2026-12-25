package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.Climb
import org.pawtrace.core.domain.activity.DataQuality
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.domain.repository.PastOuting
import org.pawtrace.core.domain.repository.PendingActivity
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val nala = SubjectId("nala")
private val outing = Outing(OutingId("1"), "Walk", Samples.START, Samples.START + 2.hours, setOf(nala))
private val activity =
    OutingActivity(
        animals =
            mapOf(
                nala to
                    ActivityStats(
                        distanceM = 1_234.5,
                        duration = 2.hours,
                        movingTime = 90.minutes,
                        movingSpeedKmh = 3.25,
                        maxSpeedKmh = 21.5,
                        climb = Climb(gainM = 300.5, lossM = 20.0, lowestM = -3.0, highestM = 1_800.0),
                        farthestM = 812.5,
                        quality = DataQuality(480, 15.seconds, gaps = 2, 4.minutes, 97, QualityLevel.HIGH),
                    ),
            ),
        // With a single position, nobody knows anything else.
        user = ActivityStats(quality = DataQuality(fixes = 1)),
    )

/** An implementation whose storage needs the subjects to exist must create `nala` first. */
public val ActivityRepositoryContract: PortContract<ActivityStorage> =
    PortContract {
        suspend fun ActivityStorage.pending() = activities.pending().first()

        suspend fun ActivityStorage.finish() {
            archive.addOutings(listOf(PastOuting(outing))).assertOk()
            activities.save(pending().single(), activity).assertOk()
        }

        case("a finished outing waits for its activity") { storage ->
            storage.outings.start(outing.copy(endedAt = null)).assertOk()
            assertEquals(emptyList(), storage.pending())
            storage.outings.finish(outing.id, Samples.START + 2.hours).assertOk()
            assertNull(storage.activities.ofOuting(outing.id).first())
            val pending = storage.pending().single()
            assertEquals(outing, pending.outing)
            storage.activities.save(pending, activity).assertOk()
            assertEquals(activity, storage.activities.ofOuting(outing.id).first())
            assertEquals(emptyList(), storage.pending())
        }
        case("another version of the algorithm computes it again") { storage ->
            storage.finish()
            val next = ActivityStats.ALGORITHM_VERSION + 1
            val pending =
                storage.activities
                    .pending(next)
                    .first()
                    .single()
            val better = activity.copy(animals = emptyMap())
            assertEquals(activity, storage.activities.ofOuting(outing.id).first(), "Until then, that is what there is")
            storage.activities.save(pending, better, next).assertOk()
            assertEquals(emptyList(), storage.activities.pending(next).first())
            assertEquals(better, storage.activities.ofOuting(outing.id).first())
        }
        case("after a change of what it depends on, it is computed again") { storage ->
            storage.finish()
            val changes: List<suspend () -> Unit> =
                listOf(
                    { storage.outings.edit(outing.copy(cut = OutingCut(subjects = setOf(nala)))).assertOk() },
                    {
                        val fix = Samples.fix(3, subject = nala).copy(outingId = outing.id)
                        storage.archive.addPositions(listOf(fix)).assertOk()
                    },
                    {
                        val place = UserLocation(Samples.PLACE, Samples.START)
                        storage.archive.addUserTrack(listOf(UserTrackPoint(outing.id, place))).assertOk()
                    },
                )
            changes.forEach { change ->
                change()
                assertNull(storage.activities.ofOuting(outing.id).first())
                storage.activities.save(storage.pending().single(), activity).assertOk()
            }
            val stored =
                storage.outings.outings
                    .first()
                    .single()
            storage.outings.edit(stored.copy(name = "Ordesa", notes = "Sun")).assertOk()
            assertEquals(activity, storage.activities.ofOuting(outing.id).first(), "The name changes nothing")
        }
        case("what was computed before a change does not count") { storage ->
            storage.archive.addOutings(listOf(PastOuting(outing))).assertOk()
            val old = storage.pending().single()
            storage.outings.edit(outing.copy(cut = OutingCut(from = Samples.START + 1.hours))).assertOk()
            storage.activities.save(old, activity).assertNotFound()
            assertNull(storage.activities.ofOuting(outing.id).first())
            assertEquals(1, storage.pending().size)
        }
        case("an animal has what it did in each outing, newest first") { storage ->
            val next = outing.copy(id = OutingId("2"), startedAt = outing.startedAt + 24.hours, endedAt = null)
            storage.archive.addOutings(listOf(PastOuting(outing))).assertOk()
            storage.activities.save(storage.pending().single(), activity).assertOk()
            storage.outings.start(next).assertOk()
            val first = AnimalOuting(outing, activity.animals.getValue(nala))
            assertEquals(listOf(first), storage.activities.ofSubject(nala).first(), "The other one goes on")

            storage.outings.finish(next.id, next.startedAt + 1.hours).assertOk()
            val stats = ActivityStats(distanceM = 500.0)
            storage.activities.save(storage.pending().single(), OutingActivity(mapOf(nala to stats))).assertOk()
            val second = AnimalOuting(next.copy(endedAt = next.startedAt + 1.hours), stats)
            assertEquals(listOf(second, first), storage.activities.ofSubject(nala).first())
            assertEquals(emptyList(), storage.activities.ofSubject(SubjectId("kira")).first())

            storage.outings.edit(outing.copy(cut = OutingCut(subjects = setOf(nala)))).assertOk()
            assertEquals(listOf(second), storage.activities.ofSubject(nala).first(), "Until it is computed again")
            storage.outings.delete(next.id).assertOk()
            assertEquals(emptyList(), storage.activities.ofSubject(nala).first())
        }
        case("the activity goes away with its outing") { storage ->
            storage.finish()
            storage.outings.delete(outing.id).assertOk()
            assertNull(storage.activities.ofOuting(outing.id).first())
            storage.activities.save(PendingActivity(outing), activity).assertNotFound()
        }
    }
