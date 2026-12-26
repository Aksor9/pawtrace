package org.pawtrace.app.navigation

import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** Every place that the app can open. Each one has its own type, so a wrong argument does not compile (SDD §14.1). */
internal sealed interface Route {
    @Serializable
    data object MapTab : Route

    @Serializable
    data object LiveMap : Route

    /** Where one animal is, and what can be asked to its collar. */
    @Serializable
    data class Animal(
        val id: String,
    ) : Route

    /** The way to one animal. */
    @Serializable
    data class Navigate(
        val id: String,
    ) : Route

    @Serializable
    data object SubjectsTab : Route

    @Serializable
    data object Subjects : Route

    /** An animal, or a new one if there is no identifier, which can already wear a collar. */
    @Serializable
    data class EditSubject(
        val id: String? = null,
        val collar: Long? = null,
    ) : Route

    @Serializable
    data object SpeciesCatalogue : Route

    @Serializable
    data object Groups : Route

    @Serializable
    data object Archive : Route

    @Serializable
    data object Nodes : Route

    @Serializable
    data class Node(
        val num: Long,
    ) : Route

    @Serializable
    data class CollarAccess(
        val num: Long,
    ) : Route

    @Serializable
    data object OutingsTab : Route

    @Serializable
    data object Outings : Route

    @Serializable
    data object NewOuting : Route

    @Serializable
    data class OutingSummary(
        val id: String,
    ) : Route

    /** @property subject `null` for the user. */
    @Serializable
    data class OutingWalk(
        val outing: String,
        val subject: String? = null,
    ) : Route

    /** As it happened. */
    @Serializable
    data class OutingReplay(
        val id: String,
    ) : Route

    @Serializable
    data class OutingCard(
        val id: String,
    ) : Route

    /** How far each collar was heard. */
    @Serializable
    data class OutingRange(
        val id: String,
    ) : Route

    @Serializable
    data class EditOuting(
        val id: String,
    ) : Route

    @Serializable
    data object MoreTab : Route

    @Serializable
    data object More : Route

    @Serializable
    data object Gateways : Route

    @Serializable
    data object OfflineMaps : Route

    @Serializable
    data object DownloadMap : Route

    @Serializable
    data object AddMapSource : Route

    @Serializable
    data object Alerts : Route

    /** A rule, or a new one if there is no identifier. */
    @Serializable
    data class EditRule(
        val id: String? = null,
    ) : Route

    @Serializable
    data object AlertLog : Route

    /** The distance between two points of the map. */
    @Serializable
    data object Measure : Route

    /** The zones and the markers. */
    @Serializable
    data object Places : Route

    /** A zone, or a new one if there is no identifier. */
    @Serializable
    data class EditZone(
        val id: String? = null,
    ) : Route

    /** A marker, or a new one if there is no identifier. */
    @Serializable
    data class EditMarker(
        val id: String? = null,
    ) : Route

    @Serializable
    data object Provisioning : Route

    /** From a new collar to one that works. */
    @Serializable
    data object SetUpCollar : Route

    /** The private channel that the nodes of the group share. */
    @Serializable
    data object GroupChannel : Route

    /** The code and the file with which another phone sees the same animals. */
    @Serializable
    data object ShareGroup : Route

    @Serializable
    data object JoinGroup : Route

    /** What the app writes in a kind of node, by its name. */
    @Serializable
    data class EditTemplate(
        val template: String,
    ) : Route

    /** Everything that goes to a file or comes from it. */
    @Serializable
    data object Share : Route

    /** All that is stored about one animal, in a file for other programs. */
    @Serializable
    data object ExportAnimal : Route

    /** The same, but only what happened in an outing, or in a part of it. */
    @Serializable
    data class ExportOuting(
        val id: String,
        val fromMs: Long? = null,
        val untilMs: Long? = null,
    ) : Route {
        constructor(id: String, part: ClosedRange<Instant>?) :
            this(id, part?.start?.toEpochMilliseconds(), part?.endInclusive?.toEpochMilliseconds())

        /** `null` for all of it. */
        val part: ClosedRange<Instant>?
            get() {
                if (fromMs == null || untilMs == null) return null
                return Instant.fromEpochMilliseconds(fromMs)..Instant.fromEpochMilliseconds(untilMs)
            }
    }

    @Serializable
    data object SaveBackup : Route

    @Serializable
    data object RestoreBackup : Route

    @Serializable
    data object Diagnostics : Route

    /** What the user can give to those who help. */
    @Serializable
    data object Report : Route

    @Serializable
    data object Packets : Route

    /** The same as [OutingRange], of the last outing. */
    @Serializable
    data object LastRange : Route

    @Serializable
    data object Settings : Route

    /** Some of the settings, by the name of the section. */
    @Serializable
    data class SettingsOf(
        val section: String,
    ) : Route

    /** What the app is used for. */
    @Serializable
    data object Usage : Route

    /** How the app talks to the nodes. */
    @Serializable
    data object Protocol : Route

    @Serializable
    data object Privacy : Route

    /** The version, the terms of use and the licenses. */
    @Serializable
    data object About : Route

    /** What others made and the app includes. */
    @Serializable
    data object Works : Route

    /** A text of the licenses, by its name. */
    @Serializable
    data class LegalText(
        val title: String,
        val text: String,
    ) : Route
}
