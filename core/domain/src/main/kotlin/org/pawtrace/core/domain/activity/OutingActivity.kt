package org.pawtrace.core.domain.activity

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId

/** What everybody did in an outing. */
public data class OutingActivity(
    /** Without those that the user left out. */
    public val animals: Map<SubjectId, ActivityStats> = emptyMap(),
    /** Without any position if the phone never knew where it was. */
    public val user: ActivityStats = ActivityStats(),
)

/** The rules of those whose activity counts, also the archived ones, because they were there. */
internal data class ActivityPlan(
    val outing: Outing,
    val animals: Map<SubjectId, SubjectRules>,
    val global: AppSettings,
) {
    val userRules: ActivityRules get() = ActivityRules.ofUser(global)

    fun rulesOf(id: SubjectId): ActivityRules = ActivityRules.ofAnimal(settingsOf(id), global)

    fun settingsOf(id: SubjectId): EffectiveSubjectSettings {
        val (subject, species) = animals.getValue(id)
        return EffectiveSubjectSettings(subject.overrides, species, global)
    }

    companion object {
        /** As the user changes the outing, the animals or the settings. `null` without an outing. */
        fun of(
            outing: Flow<Outing?>,
            subjects: SubjectRepository,
            settings: SettingsRepository,
        ): Flow<ActivityPlan?> =
            combine(outing, subjects.subjects, subjects.species, settings.settings) { one, animals, species, global ->
                one?.let { of(it, animals, species, global) }
            }.distinctUntilChanged()

        fun of(
            outing: Outing,
            subjects: List<Subject>,
            species: List<Species>,
            global: AppSettings,
        ): ActivityPlan {
            val speciesById = species.associateBy { it.id }
            val animals =
                subjects
                    .filter { it.id in outing.subjects && it.id !in outing.cut.subjects }
                    .associate { it.id to SubjectRules(it, speciesById[it.speciesId]) }
            return ActivityPlan(outing, animals, global)
        }
    }
}

internal data class SubjectRules(
    val subject: Subject,
    val species: Species?,
)
