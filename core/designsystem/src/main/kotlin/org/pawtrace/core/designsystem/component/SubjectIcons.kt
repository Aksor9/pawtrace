package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import org.pawtrace.core.designsystem.R

/** Pictures for the animals, by the key that is stored with them. S5-T01 adds more. */
object SubjectIcons {
    /** No picture: the first letter of the name, which tells several dogs apart better. */
    const val INITIAL = "initial"
    const val PAW = "paw"

    @DrawableRes
    private fun drawable(key: String): Int? = if (key == PAW) R.drawable.ic_paw else null

    /** `null` means the initial of the name, also for a key of a newer version of the app. */
    @Composable
    fun painter(key: String): Painter? = drawable(key)?.let { painterResource(it) }
}
