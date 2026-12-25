package org.pawtrace.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.diagnostics.PhoneInfo
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.legal.LegalTexts
import org.pawtrace.core.domain.legal.ThirdPartyWork
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.retention.FullDeletion
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.feature.settings.about.AboutRoute
import org.pawtrace.feature.settings.about.AboutViewModel
import org.pawtrace.feature.settings.about.TextRoute
import org.pawtrace.feature.settings.about.TextViewModel
import org.pawtrace.feature.settings.about.WorksRoute
import org.pawtrace.feature.settings.about.WorksViewModel
import org.pawtrace.feature.settings.privacy.PrivacyRoute
import org.pawtrace.feature.settings.privacy.PrivacyViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h720dp")
class AboutTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<String>()
    private val intervals = InMemoryIntervalRepository()
    private val maps = InMemoryMapRegionStore()
    private val region =
        OfflineRegion(
            id = RegionId("1"),
            sourceId = MapSourceId("basemap"),
            look = MapLook(MapSourceKind.VECTOR, "© OpenStreetMap"),
            name = "Ordesa",
            bounds = BoundingBox(LatLonE7.ofDegrees(42.5, -0.2), LatLonE7.ofDegrees(42.8, 0.2)),
            minZoom = 0,
            maxZoom = 14,
            status = RegionStatus.COMPLETED,
        )

    /** What the phone or the files of the app answer when they fail. */
    private var failure: AppError? = null
    private var deletions = 0

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun <T> answer(value: T): AppResult<T> = failure?.let { AppResult.Err(it) } ?: AppResult.Ok(value)

    private val texts =
        object : LegalTexts {
            override val appLicense = "gpl"

            override suspend fun works() = answer(listOf(ThirdPartyWork("A font", null, listOf("OFL-1.1"), "ofl")))

            override suspend fun read(text: String) = answer("The text of $text")
        }

    // Privacy

    private fun openPrivacy() {
        val deletion =
            FullDeletion(intervals) {
                deletions++
                answer(Unit)
            }
        val viewModel = PrivacyViewModel(deletion)
        val links = PrivacyLinks({ opened += "back" }, { opened += "time" }, { opened += "backup" })
        compose.setContent { PawTraceTheme { PrivacyRoute(links, viewModel = viewModel) } }
    }

    private fun askToDelete() = compose.onAllNodes(hasText(text(R.string.privacy_delete)) and hasClickAction()).onLast()

    @Test
    fun `everything is deleted only after the answer`() {
        openPrivacy()
        askToDelete().performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.privacy_delete_question)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.privacy_delete_no)).performClick()
        assertEquals(0, deletions)
        askToDelete().performScrollTo().performClick()
        askToDelete().performClick()
        compose.waitForIdle()
        assertEquals(1, deletions)
        askToDelete().assertIsNotEnabled()
    }

    @Test
    fun `a deletion that fails can be tried again`() {
        failure = AppError.Storage("erase")
        openPrivacy()
        askToDelete().performScrollTo().performClick()
        askToDelete().performClick()
        compose.onNodeWithText(text(AppError.Storage("erase").message)).performScrollTo().assertIsDisplayed()
        click(text(SuggestedAction.RETRY.label))
        compose.waitForIdle()
        assertEquals(2, deletions)
    }

    @Test
    fun `who has a fast collar knows what a deletion means for it`() {
        val state =
            IntervalState(Samples.NODE, IntervalProfile.SEARCH, TrackerIntervals(15, 15), requestedAt = Samples.START)
        runBlocking { intervals.save(state) }
        openPrivacy()
        val warning = context.resources.getQuantityString(R.plurals.privacy_fast_collars, 1, 1)
        compose.onNodeWithText(warning).performScrollTo().assertIsDisplayed()
        click(text(R.string.privacy_backup))
        click(text(R.string.privacy_choose_time))
        assertEquals(listOf("backup", "time"), opened)
    }

    // About

    @Test
    fun `the page about the app thanks the authors of the maps and leads to the licenses`() {
        val viewModel = AboutViewModel(PhoneInfo("1.2.3", "A phone", "Android"), texts, maps)
        val pages =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        val links =
            AboutLinks(
                onBack = { opened += "back" },
                onOpenText = { title, text -> opened += "$title: $text" },
                onOpenWorks = { opened += "works" },
                onOpenPrivacy = { opened += "privacy" },
            )
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides pages) {
                PawTraceTheme { AboutRoute(links, viewModel = viewModel) }
            }
        }
        compose.onNodeWithText(text(R.string.about_version, "1.2.3")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.about_no_maps)).assertExists()
        runBlocking { maps.save(region) }
        compose.onNodeWithText(region.look.attribution).performScrollTo().assertIsDisplayed()

        click(text(R.string.about_app_license))
        click(text(R.string.licenses_title))
        click(text(R.string.about_source))
        click(text(R.string.privacy_title))
        val license = "${text(R.string.about_app_license)}: gpl"
        assertEquals(listOf(license, "works", text(R.string.about_source_url), "privacy"), opened)
    }

    @Test
    fun `each work opens its license`() {
        failure = AppError.Storage("licenses")
        val viewModel = WorksViewModel(texts)
        compose.setContent {
            PawTraceTheme { WorksRoute({ title, text -> opened += "$title: $text" }, {}, viewModel = viewModel) }
        }
        failure = null
        compose.onNodeWithText(text(SuggestedAction.RETRY.label)).performClick()
        compose.onNodeWithText("A font").performClick()
        assertEquals(listOf("A font: ofl"), opened)
    }

    @Test
    fun `the text of a license can be read`() {
        failure = AppError.Storage("licenses")
        val viewModel = TextViewModel("ofl", texts)
        compose.setContent { PawTraceTheme { TextRoute("A font", "ofl", {}, viewModel = viewModel) } }
        failure = null
        compose.onNodeWithText(text(SuggestedAction.RETRY.label)).performClick()
        compose.onNodeWithText("The text of ofl").assertIsDisplayed()
    }
}
