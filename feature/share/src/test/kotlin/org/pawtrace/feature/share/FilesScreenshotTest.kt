package org.pawtrace.feature.share

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.export.TrackFormat
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.share.backup.BackupProgress
import org.pawtrace.feature.share.backup.BackupScreen
import org.pawtrace.feature.share.backup.BackupUiState
import org.pawtrace.feature.share.export.AnimalOption
import org.pawtrace.feature.share.export.ExportProgress
import org.pawtrace.feature.share.export.ExportTracksScreen
import org.pawtrace.feature.share.export.ExportTracksUiState
import org.pawtrace.feature.share.hub.ShareLinks
import org.pawtrace.feature.share.hub.ShareScreen
import org.pawtrace.feature.share.restore.BackupSummary
import org.pawtrace.feature.share.restore.HistorySummary
import org.pawtrace.feature.share.restore.RestoreActions
import org.pawtrace.feature.share.restore.RestoreScreen
import org.pawtrace.feature.share.restore.RestoreUiState
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** What goes to a file and what comes from it. */
class FilesScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val animals = listOf("Luna", "Nala").map { AnimalOption(SubjectId(it), it) }

    private fun captureExport(
        name: String,
        state: ExportTracksUiState,
        height: Int = 1000,
    ) = capture("export-$name") { ExportTracksScreen(state, {}, {}, Modifier.height(height.dp)) }

    private fun captureBackup(
        name: String,
        state: BackupUiState,
        height: Int = 1200,
    ) = capture("backup-$name") { BackupScreen(state, {}, {}, {}, Modifier.height(height.dp)) }

    private fun captureRestore(
        name: String,
        state: RestoreUiState,
        height: Int = 500,
    ) = capture("restore-$name") { RestoreScreen(state, RestoreActions(), Modifier.height(height.dp)) }

    @Test
    fun hub() = capture("share") { ShareScreen(ShareLinks({}, {}, {}, {}, {}, {}), Modifier.height(900.dp)) }

    @Test
    fun exportLoading() = captureExport("loading", ExportTracksUiState.Loading, height = 400)

    @Test
    fun exportEmpty() = captureExport("empty", ExportTracksUiState.Empty, height = 500)

    @Test
    fun exportOuting() {
        val part = Samples.START + 10.minutes..Samples.START + 95.minutes
        val state = ExportTracksUiState.Ready("Peña Oroel", animals, chosen = null, part = part)
        captureExport("outing", state, height = 1350)
    }

    @Test
    fun exportError() =
        captureExport(
            "error",
            ExportTracksUiState.Ready(
                outing = null,
                animals,
                animals.last().id,
                TrackFormat.CSV,
                ExportProgress.Failed(AppError.Storage("write file")),
            ),
            height = 1500,
        )

    @Test
    fun backupLoading() = captureBackup("loading", BackupUiState.Loading, height = 400)

    @Test
    fun backupDemo() = captureBackup("demo", BackupUiState.Demo, height = 500)

    @Test
    fun backupChoice() = captureBackup("choice", BackupUiState.Ready())

    @Test
    fun backupSaved() =
        captureBackup(
            "saved",
            BackupUiState.Ready(withHistory = false, Secret("tres perras"), BackupProgress.Saved),
            height = 1350,
        )

    @Test
    fun backupError() {
        val state =
            BackupUiState.Ready(
                password = Secret("tres perras"),
                progress = BackupProgress.Failed(AppError.Storage("write file")),
            )
        captureBackup("error", state, height = 1450)
    }

    @Test
    fun restoreStart() = captureRestore("start", RestoreUiState.Start())

    @Test
    fun restoreError() =
        captureRestore("error", RestoreUiState.Start(error = AppError.DocumentUnreadable), height = 800)

    @Test
    fun restoreLocked() =
        captureRestore("locked", RestoreUiState.Locked(Unlocking(Secret("tres gatas"), error = AppError.WrongPassword)))

    @Test
    fun restoreReview() {
        val summary =
            BackupSummary(
                createdAt = Samples.START,
                now = Samples.START + 40.days,
                animals = 3,
                knownAnimals = 1,
                gateways = 1,
                alerts = 5,
                zones = 2,
                markers = 1,
                mapSources = 1,
                history = HistorySummary(outings = 12, positions = 34_567),
                channel = "Montaña",
                replacedChannel = "Perras",
            )
        captureRestore("review", RestoreUiState.Review(summary), height = 1300)
    }

    @Test
    fun restoreWithoutKeys() {
        val summary = BackupSummary(Samples.START, now = Samples.START, animals = 1)
        captureRestore("without-keys", RestoreUiState.Review(summary), height = 1000)
    }

    @Test
    fun restoreDone() = captureRestore("done", RestoreUiState.Restored)
}
