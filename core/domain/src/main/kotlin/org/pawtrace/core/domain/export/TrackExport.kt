package org.pawtrace.core.domain.export

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.activity.ActivityRules
import org.pawtrace.core.domain.activity.knownPartsOf
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject
import kotlin.time.Instant

/** Takes the positions of the animals to a file that other programs open (RF-EXP-01). */
public class TrackExport(
    private val subjects: SubjectRepository,
    private val outings: OutingRepository,
    private val positions: PositionRepository,
    private val settings: SettingsRepository,
    private val files: TextFiles,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
) {
    /** Fails with [AppError.NotFound] if the outing or the animal is no longer there. */
    public suspend fun read(selection: TrackSelection): AppResult<Tracks> =
        withContext(dispatchers.default) {
            val all = subjects.subjects.first()
            val known = outings.outings.first()
            when (selection) {
                is TrackSelection.OfOuting -> ofOuting(known.find { it.id == selection.id }, selection, all)
                is TrackSelection.OfAnimal -> ofAnimal(all.find { it.id == selection.id }, known)
            }
        }

    /** Takes the place of whatever the file had. */
    public suspend fun write(
        tracks: Tracks,
        format: TrackFormat,
        address: String,
    ): AppResult<Unit> =
        files.write(address) { output ->
            val text =
                when (format) {
                    TrackFormat.GPX -> GpxText.of(tracks, clock.now())
                    TrackFormat.GEOJSON -> GeoJsonTracks.of(tracks)
                    TrackFormat.CSV -> CsvTracks.of(tracks)
                }
            text.forEach { output.write(it) }
            AppResult.Ok(Unit)
        }

    private suspend fun ofOuting(
        outing: Outing?,
        selection: TrackSelection.OfOuting,
        subjects: List<Subject>,
    ): AppResult<Tracks> {
        if (outing == null) return AppResult.Err(AppError.NotFound("outing"))
        val part = selection.part
        val fixes =
            positions
                .ofOuting(outing.id)
                .first()
                .filter { part == null || it.fixTime in part }
                .groupBy { it.subjectId }
        val chosen = subjects.filter { it.id in outing.subjects && (selection.subject ?: it.id) == it.id }
        val animals = chosen.sortedBy { it.name }.map { trackOf(it, fixes[it.id].orEmpty()) }
        return AppResult.Ok(Tracks(outing.name, outing.startedAt, animals, mapOf(outing.id to outing.name)))
    }

    private suspend fun ofAnimal(
        subject: Subject?,
        outings: List<Outing>,
    ): AppResult<Tracks> {
        if (subject == null) return AppResult.Err(AppError.NotFound("subject"))
        val fixes = positions.track(subject.id, since = Instant.DISTANT_PAST).first()
        val names = outings.associate { it.id to it.name }
        return AppResult.Ok(Tracks(subject.name, clock.now(), listOf(trackOf(subject, fixes)), names))
    }

    private suspend fun trackOf(
        subject: Subject,
        fixes: List<PositionFix>,
    ): AnimalTrack {
        val global = settings.settings.first()
        val species = subjects.species.first().find { it.id == subject.speciesId }
        val own = EffectiveSubjectSettings(subject.overrides, species, global)
        val parts = ActivityRules.ofAnimal(own, global).knownPartsOf(fixes, global)
        return AnimalTrack(subject, fixes.sortedBy { it.fixTime }, parts)
    }
}
