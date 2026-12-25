package org.pawtrace.feature.share

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertNotNull

internal typealias Screen = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

internal fun Screen.text(
    @StringRes id: Int,
    vararg arguments: Any,
): String = activity.getString(id, *arguments)

internal fun Screen.shows(text: String) = onNode(hasText(text)).performScrollTo().assertIsDisplayed()

internal fun Screen.click(text: String) {
    onNode(hasText(text)).performScrollTo().performClick()
}

internal fun Screen.click(
    @StringRes text: Int,
) = click(text(text))

internal fun Screen.setLocked(isLocked: Boolean) =
    shadowOf(activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(isLocked)

/** What Android answers to what the app has asked for. */
internal fun Screen.answer(
    file: String? = null,
    result: Int = Activity.RESULT_OK,
): Intent =
    runOnIdle {
        val question = assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent
        shadowOf(activity).receiveResult(question, result, file?.let { Intent().setData(Uri.parse(it)) })
        question
    }
