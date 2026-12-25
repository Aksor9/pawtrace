package org.pawtrace.core.designsystem.format

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.domain.freshness.Freshness
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@RunWith(AndroidJUnit4::class)
class TextsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val ages =
        listOf(
            // The clock of a collar can be ahead of that of the phone.
            (-5).seconds,
            59.seconds,
            60.seconds,
            59.minutes + 59.seconds,
            1.hours,
            23.hours + 59.minutes,
            1.days,
            2.days + 23.hours,
        )

    @Test
    fun `an age gets coarser as it grows`() =
        assertTexts(
            listOf(
                "0 s ago",
                "59 s ago",
                "1 min ago",
                "59 min ago",
                "1 h 0 min ago",
                "23 h 59 min ago",
                "1 day ago",
                "2 days ago",
            ),
        ) { ages.map { ageText(it) } }

    @Test
    @Config(qualifiers = "es")
    fun `ages are in Spanish too`() =
        assertTexts(
            listOf(
                "hace 0 s",
                "hace 59 s",
                "hace 1 min",
                "hace 59 min",
                "hace 1 h 0 min",
                "hace 23 h 59 min",
                "hace 1 día",
                "hace 2 días",
            ),
        ) { ages.map { ageText(it) } }

    @Test
    fun `a duration has no seconds`() =
        assertTexts(listOf("0 min", "59 min", "1 h 0 min", "26 h 5 min")) {
            listOf(59.seconds, 59.minutes + 59.seconds, 1.hours, 26.hours + 5.minutes).map { durationText(it) }
        }

    @Test
    fun `a pace has seconds while they matter`() =
        assertTexts(listOf("15 s", "90 s", "2 min", "1 h 30 min", "12 h")) {
            listOf(15.seconds, 90.seconds, 130.seconds, 90.minutes, 12.hours).map { intervalText(it) }
        }

    @Test
    fun `a bearing has the name of the nearest compass point`() =
        assertTexts(
            listOf(
                "to the north",
                "to the north",
                "to the northeast",
                "to the east",
                "to the southeast",
                "to the south",
                "to the southwest",
                "to the west",
                "to the northwest",
                "to the north",
            ),
        ) { listOf(0.0, 22.0, 23.0, 90.0, 135.0, 180.0, 225.0, -90.0, 337.0, 338.0).map { compassText(it) } }

    @Test
    fun `a bearing is an hour of the clock`() {
        val hours =
            mapOf(
                0f to 12,
                14f to 12,
                16f to 1,
                90f to 3,
                180f to 6,
                344f to 11,
                346f to 12,
                360f to 12,
                -90f to 9,
            )
        assertEquals(hours, hours.mapValues { (bearing, _) -> clockHour(bearing) })
    }

    @Test
    @Config(qualifiers = "es")
    fun `one o'clock is singular in Spanish`() =
        assertTexts(listOf("A la 1 en el reloj", "A las 3 en el reloj")) {
            listOf(clockDirectionText(30f), clockDirectionText(90f))
        }

    @Test
    fun `every state has its own name`() =
        assertTexts(Freshness.entries.size) {
            Freshness.entries
                .map { freshnessText(it) }
                .distinct()
                .size
        }

    @Test
    fun `an error has the message of its code`() =
        // An error without a sample here is still safe: the `when` that maps them is exhaustive.
        errors.forEach { assertEquals(it.messageKey, context.resources.getResourceEntryName(it.message)) }

    @Test
    fun `every action has its own label`() {
        val labels = SuggestedAction.entries.map { context.getString(it.label) }
        assertEquals(labels.distinct(), labels)
    }

    private val errors =
        listOf(
            AppError.NotConnected,
            AppError.GatewayUnreachable,
            AppError.BluetoothOff,
            AppError.BluetoothNotAllowed,
            AppError.WrongPin,
            AppError.PairingOutdated,
            AppError.NotAGateway,
            AppError.FirmwareTooOld,
            AppError.RegionNotSet,
            AppError.LocalNetworkNotAllowed,
            AppError.SearchFailed(1),
            AppError.LocationNotAllowed,
            AppError.LocationOff,
            AppError.NoChannel,
            AppError.NotAuthorized,
            AppError.Refused("x"),
            AppError.NoPosition,
            AppError.CollarResting,
            AppError.PublicChannel,
            AppError.AdministratorsFull,
            AppError.Timeout("x"),
            AppError.InvalidInput("x"),
            AppError.NotFound("x"),
            AppError.InUse("x"),
            AppError.PictureUnreadable,
            AppError.OutingInProgress,
            AppError.MapFileDamaged,
            AppError.MapFileUnsupported,
            AppError.MapRangesNotAllowed,
            AppError.MapDownloadInterrupted,
            AppError.MapNotAvailable,
            AppError.MapAreaEmpty,
            AppError.MapAreaTooBig,
            AppError.MapAccessDenied,
            AppError.MapCatalogueInvalid,
            AppError.MapNoSpace,
            AppError.MapStorageFull,
            AppError.NotificationsBlocked,
            AppError.Storage("x"),
            AppError.FileTooBig,
            AppError.ZoneFileUnreadable,
            AppError.DocumentUnreadable,
            AppError.DocumentTooNew,
            AppError.PasswordNeeded,
            AppError.WrongPassword,
            AppError.ChannelLinkUnsupported,
            AppError.Unexpected("x"),
        )

    private fun <T> assertTexts(
        expected: T,
        actual: @Composable () -> T,
    ) {
        var result: T? = null
        compose.setContent { result = actual() }
        compose.runOnIdle { assertEquals(expected, result) }
    }
}
