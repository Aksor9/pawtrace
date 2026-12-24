package org.pawtrace.app

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import kotlin.test.assertEquals

/** Secrets and positions never leave the phone in a copy made by Android (SDD §15.3). */
@RunWith(AndroidJUnit4::class)
class BackupRulesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `there are no copies in the cloud`() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `only the settings travel to another phone`() {
        val rules = mutableListOf<String>()
        context.resources.getXml(R.xml.data_extraction_rules).use { xml ->
            var section = ""
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                when (xml.name) {
                    "cloud-backup", "device-transfer" -> {
                        section = xml.name
                    }

                    "include", "exclude" -> {
                        rules += "$section ${xml.name} " +
                            "${xml.getAttributeValue(null, "domain")}/${xml.getAttributeValue(null, "path")}"
                    }
                }
            }
        }
        val expected = listOf("cloud-backup include file/settings.json", "device-transfer include file/settings.json")
        assertEquals(expected, rules)
    }
}
