package org.pawtrace.app.navigation

import androidx.compose.runtime.Composable
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.alerts.AlertsLinks
import org.pawtrace.feature.alerts.list.AlertsRoute
import org.pawtrace.feature.alerts.log.AlertLogRoute
import org.pawtrace.feature.alerts.rule.EditRuleRoute
import org.pawtrace.feature.diagnostics.DiagnosticsLinks
import org.pawtrace.feature.diagnostics.DiagnosticsRoute
import org.pawtrace.feature.diagnostics.packets.PacketsRoute
import org.pawtrace.feature.diagnostics.report.CrashNotice
import org.pawtrace.feature.diagnostics.report.ReportRoute
import org.pawtrace.feature.gateways.GatewaysRoute
import org.pawtrace.feature.map.MapLinks
import org.pawtrace.feature.map.MapRoute
import org.pawtrace.feature.map.animal.AnimalLinks
import org.pawtrace.feature.map.animal.AnimalRoute
import org.pawtrace.feature.map.measure.MeasureRoute
import org.pawtrace.feature.map.places.EditMarkerRoute
import org.pawtrace.feature.map.places.EditZoneRoute
import org.pawtrace.feature.map.places.PlacesLinks
import org.pawtrace.feature.map.places.PlacesRoute
import org.pawtrace.feature.navigate.NavigateRoute
import org.pawtrace.feature.offlinemaps.download.DownloadMapRoute
import org.pawtrace.feature.offlinemaps.list.OfflineMapsRoute
import org.pawtrace.feature.offlinemaps.source.AddSourceRoute
import org.pawtrace.feature.outings.NewOutingLinks
import org.pawtrace.feature.outings.OutingsLinks
import org.pawtrace.feature.outings.ReplayLinks
import org.pawtrace.feature.outings.SummaryLinks
import org.pawtrace.feature.outings.card.CardRoute
import org.pawtrace.feature.outings.edit.EditOutingRoute
import org.pawtrace.feature.outings.list.OutingsRoute
import org.pawtrace.feature.outings.range.RangeRoute
import org.pawtrace.feature.outings.replay.ReplayRoute
import org.pawtrace.feature.outings.start.NewOutingRoute
import org.pawtrace.feature.outings.summary.SummaryRoute
import org.pawtrace.feature.outings.walk.WalkRoute
import org.pawtrace.feature.provisioning.access.CollarAccessRoute
import org.pawtrace.feature.provisioning.collar.CollarSetupLinks
import org.pawtrace.feature.provisioning.collar.CollarSetupRoute
import org.pawtrace.feature.provisioning.group.GroupChannelLinks
import org.pawtrace.feature.provisioning.group.GroupChannelRoute
import org.pawtrace.feature.provisioning.setup.NodeSetupLinks
import org.pawtrace.feature.provisioning.setup.NodeSetupRoute
import org.pawtrace.feature.provisioning.template.EditTemplateRoute
import org.pawtrace.feature.settings.AboutLinks
import org.pawtrace.feature.settings.PrivacyLinks
import org.pawtrace.feature.settings.SettingsLinks
import org.pawtrace.feature.settings.about.AboutRoute
import org.pawtrace.feature.settings.about.TextRoute
import org.pawtrace.feature.settings.about.WorksRoute
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.home.SettingsRoute
import org.pawtrace.feature.settings.privacy.PrivacyRoute
import org.pawtrace.feature.settings.protocol.ProtocolRoute
import org.pawtrace.feature.settings.section.SectionRoute
import org.pawtrace.feature.settings.usage.UsageRoute
import org.pawtrace.feature.share.backup.BackupRoute
import org.pawtrace.feature.share.export.ExportTracksRoute
import org.pawtrace.feature.share.group.ShareGroupRoute
import org.pawtrace.feature.share.hub.ShareLinks
import org.pawtrace.feature.share.hub.ShareScreen
import org.pawtrace.feature.share.join.JoinGroupLinks
import org.pawtrace.feature.share.join.JoinGroupRoute
import org.pawtrace.feature.share.restore.RestoreRoute
import org.pawtrace.feature.subjects.archive.ArchiveRoute
import org.pawtrace.feature.subjects.edit.AnimalToEdit
import org.pawtrace.feature.subjects.edit.EditSubjectRoute
import org.pawtrace.feature.subjects.groups.GroupsRoute
import org.pawtrace.feature.subjects.list.SubjectsLinks
import org.pawtrace.feature.subjects.list.SubjectsRoute
import org.pawtrace.feature.subjects.nodes.NodeRoute
import org.pawtrace.feature.subjects.nodes.NodesRoute
import org.pawtrace.feature.subjects.species.SpeciesRoute
import kotlin.time.Instant

/** What each feature shows. A test can put something simpler in its place. */
internal class FeatureScreens(
    /** The main screen. */
    val map: @Composable (links: MapLinks) -> Unit = { MapRoute(it) },
    val animal: @Composable (id: SubjectId, links: AnimalLinks) -> Unit = { id, links -> AnimalRoute(id, links) },
    val navigate: @Composable (id: SubjectId, onClose: () -> Unit) -> Unit =
        { id, onClose -> NavigateRoute(id, onClose) },
    val subjects: @Composable (links: SubjectsLinks) -> Unit = { SubjectsRoute(it) },
    val editSubject: @Composable (animal: AnimalToEdit, onClose: () -> Unit, onEditSpecies: () -> Unit) -> Unit =
        { animal, onClose, onEditSpecies -> EditSubjectRoute(animal, onClose, onEditSpecies) },
    val species: @Composable (onBack: () -> Unit) -> Unit = { SpeciesRoute(it) },
    val groups: @Composable (onBack: () -> Unit) -> Unit = { GroupsRoute(it) },
    val archive: @Composable (onOpen: (SubjectId) -> Unit, onBack: () -> Unit) -> Unit =
        { onOpen, onBack -> ArchiveRoute(onOpen, onBack) },
    val nodes: @Composable (onOpen: (NodeNum) -> Unit, onBack: () -> Unit) -> Unit =
        { onOpen, onBack -> NodesRoute(onOpen, onBack) },
    val node: @Composable (num: NodeNum, onBack: () -> Unit, onOpenAccess: () -> Unit) -> Unit =
        { num, onBack, onOpenAccess -> NodeRoute(num, onBack, onOpenAccess) },
    val collarAccess: @Composable (collar: NodeNum, onBack: () -> Unit) -> Unit =
        { collar, onBack -> CollarAccessRoute(collar, onBack) },
    val outings: @Composable (links: OutingsLinks) -> Unit = { OutingsRoute(it) },
    val newOuting: @Composable (links: NewOutingLinks) -> Unit = { NewOutingRoute(it) },
    val outingSummary: @Composable (id: OutingId, links: SummaryLinks) -> Unit =
        { id, links -> SummaryRoute(id, links) },
    val outingWalk: @Composable (outing: OutingId, subject: SubjectId?, onBack: () -> Unit) -> Unit =
        { outing, subject, onBack -> WalkRoute(outing, subject, onBack) },
    val outingReplay: @Composable (id: OutingId, links: ReplayLinks) -> Unit = { id, links -> ReplayRoute(id, links) },
    val outingCard: @Composable (id: OutingId, onBack: () -> Unit) -> Unit = { id, onBack -> CardRoute(id, onBack) },
    val outingRange: @Composable (outing: OutingId?, onNewOuting: () -> Unit, onBack: () -> Unit) -> Unit =
        { outing, onNewOuting, onBack -> RangeRoute(outing, onNewOuting, onBack) },
    val editOuting: @Composable (id: OutingId, onClose: () -> Unit) -> Unit =
        { id, onClose -> EditOutingRoute(id, onClose) },
    val gateways: @Composable (onBack: () -> Unit) -> Unit = { GatewaysRoute(it) },
    val offlineMaps: @Composable (onDownload: () -> Unit, onBack: () -> Unit) -> Unit =
        { onDownload, onBack -> OfflineMapsRoute(onDownload, onBack) },
    val downloadMap: @Composable (onClose: () -> Unit, onAddSource: () -> Unit) -> Unit =
        { onClose, onAddSource -> DownloadMapRoute(onClose, onAddSource) },
    val addMapSource: @Composable (onClose: () -> Unit) -> Unit = { AddSourceRoute(it) },
    val alerts: @Composable (links: AlertsLinks) -> Unit = { AlertsRoute(it) },
    val editRule: @Composable (id: RuleId?, onNewZone: () -> Unit, onClose: () -> Unit) -> Unit =
        { id, onNewZone, onClose -> EditRuleRoute(id, onNewZone, onClose) },
    val alertLog: @Composable (onBack: () -> Unit) -> Unit = { AlertLogRoute(it) },
    val measure: @Composable (onBack: () -> Unit) -> Unit = { MeasureRoute(it) },
    val places: @Composable (links: PlacesLinks) -> Unit = { PlacesRoute(it) },
    val editZone: @Composable (id: GeofenceId?, onClose: () -> Unit) -> Unit =
        { id, onClose -> EditZoneRoute(id, onClose) },
    val editMarker: @Composable (id: MarkerId?, onClose: () -> Unit) -> Unit =
        { id, onClose -> EditMarkerRoute(id, onClose) },
    val collarSetup: @Composable (links: CollarSetupLinks) -> Unit = { CollarSetupRoute(it) },
    val nodeSetup: @Composable (links: NodeSetupLinks) -> Unit = { NodeSetupRoute(it) },
    val groupChannel: @Composable (links: GroupChannelLinks) -> Unit = { GroupChannelRoute(it) },
    val shareGroup: @Composable (onOpenGroup: () -> Unit, onBack: () -> Unit) -> Unit =
        { onOpenGroup, onBack -> ShareGroupRoute(onOpenGroup, onBack) },
    val joinGroup: @Composable (links: JoinGroupLinks) -> Unit = { JoinGroupRoute(it) },
    val share: @Composable (links: ShareLinks) -> Unit = { ShareScreen(it) },
    val exportTracks: @Composable (outing: OutingId?, part: ClosedRange<Instant>?, onBack: () -> Unit) -> Unit =
        { outing, part, onBack -> ExportTracksRoute(outing, onBack, part = part) },
    val saveBackup: @Composable (onBack: () -> Unit) -> Unit = { BackupRoute(it) },
    val restoreBackup: @Composable (onBack: () -> Unit) -> Unit = { RestoreRoute(it) },
    val editTemplate: @Composable (template: NodeTemplate, onBack: () -> Unit) -> Unit =
        { template, onBack -> EditTemplateRoute(template, onBack) },
    val diagnostics: @Composable (links: DiagnosticsLinks) -> Unit = { DiagnosticsRoute(it) },
    val report: @Composable (onBack: () -> Unit) -> Unit = { ReportRoute(it) },
    val packets: @Composable (onBack: () -> Unit) -> Unit = { PacketsRoute(it) },
    val settings: @Composable (links: SettingsLinks) -> Unit = { SettingsRoute(it) },
    val settingsOf: @Composable (section: SettingsSection, onBack: () -> Unit) -> Unit =
        { section, onBack -> SectionRoute(section, onBack) },
    val usage: @Composable (onBack: () -> Unit) -> Unit = { UsageRoute(onBack = it) },
    val protocol: @Composable (onBack: () -> Unit) -> Unit = { ProtocolRoute(it) },
    val privacy: @Composable (links: PrivacyLinks) -> Unit = { PrivacyRoute(it) },
    val about: @Composable (links: AboutLinks) -> Unit = { AboutRoute(it) },
    val works: @Composable (onOpenText: (title: String, text: String) -> Unit, onBack: () -> Unit) -> Unit =
        { onOpenText, onBack -> WorksRoute(onOpenText, onBack) },
    val legalText: @Composable (title: String, text: String, onBack: () -> Unit) -> Unit =
        { title, text, onBack -> TextRoute(title, text, onBack) },
    val crashNotice: @Composable (onOpenReport: () -> Unit) -> Unit = { CrashNotice(it) },
)
