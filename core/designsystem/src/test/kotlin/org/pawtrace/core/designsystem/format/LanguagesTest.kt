package org.pawtrace.core.designsystem.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class LanguagesTest {
    @Test
    fun `each language has its own name`() {
        val languages = ApplicationProvider.getApplicationContext<Context>().resources.appLanguages()
        assertEquals(listOf("English", "Español"), languages.map(::languageName))
        assertEquals("Português (Brasil)", languageName("pt-BR"))
    }
}
