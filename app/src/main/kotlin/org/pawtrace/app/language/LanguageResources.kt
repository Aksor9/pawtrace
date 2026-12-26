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
internal class LanguageResources(
    private val base: Context,
) {
    @Volatile
    private var last = "" to base

    /** The application lives longer than the choice of the user, so it looks each time. */
    val current: Resources
        get() {
            val tag = base.savedLanguage
            if (tag != last.first) {
                last = tag to base.speaking(tag)
                // Android writes the dates in the language of the process.
                LocaleList.setDefault(last.second.resources.configuration.locales)
            }
            return last.second.resources
        }

    companion object {
        /** `null` since version 13, where Android does it on its own. */
        fun of(base: Context): LanguageResources? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) null else LanguageResources(base)
    }
}

private class LanguageContext(
    base: Context,
    private val texts: LanguageResources,
) : ContextWrapper(base) {
    override fun getResources(): Resources = texts.current
}

/**
 * Each screen has to begin with it. The application cannot, because Android needs to find its own context under it to
 * wake it up, and closes the app otherwise.
 */
internal fun Context.inAppLanguage(): Context = LanguageResources.of(this)?.let { LanguageContext(this, it) } ?: this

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

/** The last one that the app gave to Android, since version 13. */
internal var Context.languageGiven: String
    get() = preferences.getString(GIVEN, null).orEmpty()
    set(value) = preferences.edit { putString(GIVEN, value) }

private val Context.preferences get() = getSharedPreferences("language", Context.MODE_PRIVATE)

private const val TAG = "tag"
private const val GIVEN = "given"
