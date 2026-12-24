package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import org.pawtrace.core.designsystem.R

/** Pictures for the animals, by the key that is stored with them. */
object SubjectIcons {
    /** No picture: the first letter of the name, which tells several dogs apart better. */
    const val INITIAL = "initial"
    const val PAW = "paw"

    /** What the user can choose, in the order of the form. */
    val all: List<SubjectIcon> =
        listOf(
            SubjectIcon(INITIAL, null, R.string.icon_initial),
            SubjectIcon(PAW, R.drawable.ic_paw, R.string.icon_paw),
            SubjectIcon("dog", R.drawable.ic_dog, R.string.icon_dog),
            SubjectIcon("dog-side", R.drawable.ic_dog_side, R.string.icon_dog_side),
            SubjectIcon("cat", R.drawable.ic_cat, R.string.icon_cat),
            SubjectIcon("horse", R.drawable.ic_horse, R.string.icon_horse),
            SubjectIcon("donkey", R.drawable.ic_donkey, R.string.icon_donkey),
            SubjectIcon("cow", R.drawable.ic_cow, R.string.icon_cow),
            SubjectIcon("sheep", R.drawable.ic_sheep, R.string.icon_sheep),
            SubjectIcon("pig", R.drawable.ic_pig, R.string.icon_pig),
            SubjectIcon("bird", R.drawable.ic_bird, R.string.icon_bird),
            SubjectIcon("bell", R.drawable.ic_bell, R.string.icon_bell),
            SubjectIcon("star", R.drawable.ic_star, R.string.icon_star),
            SubjectIcon("heart", R.drawable.ic_heart, R.string.icon_heart),
        )

    /** `null` means the initial of the name, also for a key of a newer version of the app. */
    @Composable
    fun painter(key: String): Painter? = all.find { it.key == key }?.drawable?.let { painterResource(it) }
}

class SubjectIcon internal constructor(
    val key: String,
    @param:DrawableRes internal val drawable: Int?,
    /** What it is, for those who do not see it. */
    @param:StringRes val label: Int,
)
