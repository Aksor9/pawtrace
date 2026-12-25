package org.pawtrace.app.language

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit

/**
 * Finds the texts in the language of the app, for the versions of Android that only know that of the phone. The
 * first screen comes before the settings are read, so there is a copy of the language here.
 */
internal class LanguageContext(
    base: Context,
) : ContextWrapper(base) {
    @Volatile
    private var last = "" to base

    /** The application lives longer than the choice of the user, so it looks each time. */
    override fun getResources(): Resources {
        val tag = baseContext.savedLanguage
        if (tag != last.first) {
            last = tag to baseContext.speaking(tag)
            // Android writes the dates in the language of the process.
            LocaleList.setDefault(last.second.resources.configuration.locales)
        }
        return last.second.resources
    }
}

/** Each part of the app that Android starts has to begin with it. */
internal fun Context.inAppLanguage(): Context =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) this else LanguageContext(this)

private fun Context.speaking(tag: String): Context {
    if (tag.isEmpty()) return this
    val onlyLanguage =
        Configuration().apply {
            // Otherwise it would ignore the text size of the phone.
            fontScale = 0f
            setLocales(LocaleList.forLanguageTags(tag))
        }
    return createConfigurationContext(onlyLanguage)
}

/** The tag of the language, empty for that of the phone. */
internal var Context.savedLanguage: String
    get() = preferences.getString(TAG, null).orEmpty()
    set(value) = preferences.edit { putString(TAG, value) }

private val Context.preferences get() = getSharedPreferences("language", Context.MODE_PRIVATE)

private const val TAG = "tag"
