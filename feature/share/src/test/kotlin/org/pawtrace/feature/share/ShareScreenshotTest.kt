package org.pawtrace.feature.share

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.domain.sharing.AnimalChange
import org.pawtrace.core.domain.sharing.AnimalReview
import org.pawtrace.core.domain.sharing.GroupPackage
import org.pawtrace.core.domain.sharing.GroupReview
import org.pawtrace.core.domain.sharing.QrText
import org.pawtrace.core.domain.sharing.SharedAnimal
import org.pawtrace.core.model.ColorArgb
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.share.group.ShareGroupActions
import org.pawtrace.feature.share.group.ShareGroupScreen
import org.pawtrace.feature.share.group.ShareGroupUiState
import org.pawtrace.feature.share.group.SharingProgress
import org.pawtrace.feature.share.join.JoinGroupActions
import org.pawtrace.feature.share.join.JoinGroupScreen
import org.pawtrace.feature.share.join.JoinGroupUiState
import org.pawtrace.feature.share.qr.QrCode

class ShareScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private fun captureShare(
        name: String,
        state: ShareGroupUiState,
        height: Int = 760,
    ) = capture("share-$name") { ShareGroupScreen(state, ShareGroupActions(), Modifier.height(height.dp)) }

    private fun captureJoin(
        name: String,
        state: JoinGroupUiState,
        height: Int = 760,
    ) = capture("join-$name") {
        JoinGroupScreen(state, JoinGroupActions(), Modifier.height(height.dp), camera = { Box(it) })
    }

    @Test
    fun shareLoading() = captureShare("loading", ShareGroupUiState.Loading, height = 400)

    @Test
    fun shareEmpty() = captureShare("empty", ShareGroupUiState.NoChannel)

    @Test
    fun shareError() = captureShare("error", ShareGroupUiState.Failed(AppError.Storage("read secret")))

    @Test
    fun shareChoice() = captureShare("choice", ShareGroupUiState.Ready("Montaña", animals = 2), height = 1350)

    @Test
    fun shareCode() {
        val code = requireNotNull(QrCode.of(QrText.of("The group of the mountain, with Luna and Nala")))
        val state =
            ShareGroupUiState.Ready("Montaña", 2, Secret("tres perras"), progress = SharingProgress.Code(code))
        captureShare("code", state, height = 1250)
    }

    @Test
    fun shareProblems() {
        val state =
            ShareGroupUiState.Ready("Montaña", 2, Secret("corta"), SharingProgress.LockMissing)
        captureShare("problems", state, height = 1300)
    }

    @Test
    fun joinStart() = captureJoin("start", JoinGroupUiState.Start())

    @Test
    fun joinError() = captureJoin("error", JoinGroupUiState.Start(error = AppError.CameraNotAllowed), height = 1000)

    @Test
    fun joinScanning() =
        captureJoin("scanning", JoinGroupUiState.Start(isScanning = true, error = AppError.DocumentUnreadable))

    @Test
    fun joinLocked() =
        captureJoin(
            "locked",
            JoinGroupUiState.Locked(Unlocking(Secret("tres gatas"), error = AppError.WrongPassword)),
            500,
        )

    @Test
    fun joinReview() {
        val luna = SharedAnimal("Luna", Samples.DOG.id, ColorArgb(0xFFE0_7A5F), "dog", NodeNum(7))
        val nala = SharedAnimal("Nala", Samples.DOG.id, ColorArgb(0xFF3D_7EA6), "dog", NodeNum(8))
        val kira = SharedAnimal("Kira", Samples.DOG.id, ColorArgb(0xFF81_B29A), "dog", NodeNum(9))
        val group =
            GroupPackage(
                GroupChannel("Montaña", Secret(ByteArray(32))),
                NetworkMode.SHARED,
                RadioPreset.LONG_FAST,
                listOf(Samples.DOG),
                listOf(luna, nala, kira),
            )
        val review =
            GroupReview(
                group,
                replacedChannel = "Perras",
                isNetworkChanged = true,
                animals =
                    listOf(
                        AnimalReview(luna),
                        AnimalReview(
                            nala,
                            Samples.subject("Nala"),
                            setOf(AnimalChange.LOOK, AnimalChange.COLLAR),
                            Samples.owned(Samples.NODE, Samples.START),
                            leftWithoutCollar = Samples.subject("Toby"),
                        ),
                        AnimalReview(kira, Samples.subject("Kira")),
                    ),
            )
        captureJoin("review", JoinGroupUiState.Review(review), height = 1400)
    }

    @Test
    fun joinDone() = captureJoin("done", JoinGroupUiState.Joined("Montaña", needsNode = true), height = 500)
}
