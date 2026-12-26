package org.pawtrace.core.designsystem.format

import android.content.res.Resources
import org.pawtrace.core.designsystem.R
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/** The tags of the languages that the app has. */
fun Resources.appLanguages(): List<String> =
    getXml(R.xml.locales_config).use { file ->
        buildList {
            while (file.next() != XmlPullParser.END_DOCUMENT) {
                if (file.eventType == XmlPullParser.START_TAG && file.name == "locale") {
                    add(file.getAttributeValue(ANDROID, "name"))
                }
            }
        }
    }

/** Its name in the language itself, so that whoever speaks it finds it. */
fun languageName(tag: String): String {
    val language = Locale.forLanguageTag(tag)
    return language.getDisplayName(language).replaceFirstChar { it.titlecase(language) }
}

private const val ANDROID = "http://schemas.android.com/apk/res/android"
