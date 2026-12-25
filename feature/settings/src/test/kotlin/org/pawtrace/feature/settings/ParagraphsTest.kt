package org.pawtrace.feature.settings

import org.junit.Test
import org.pawtrace.feature.settings.about.paragraphsOf
import kotlin.test.assertEquals

class ParagraphsTest {
    @Test
    fun `the lines of a paragraph are one`() {
        val text =
            """
            Redistribution and use in source and binary forms, with or without
            modification, are permitted provided that the following conditions are
            met:

            * Redistributions of source code must retain the above copyright
              notice, this list of conditions and the following disclaimer.
            * Redistributions in binary form must reproduce the above copyright
              notice.
            """.trimIndent()
        val expected =
            listOf(
                "Redistribution and use in source and binary forms, with or without modification, are permitted " +
                    "provided that the following conditions are met:",
                "* Redistributions of source code must retain the above copyright notice, this list of conditions " +
                    "and the following disclaimer.\n" +
                    "* Redistributions in binary form must reproduce the above copyright notice.",
            )
        assertEquals(expected, paragraphsOf(text))
    }

    @Test
    fun `titles and names keep their lines and the rulers go away`() {
        val text =
            """

            -----------------------------
            GNU GENERAL PUBLIC LICENSE
               Version 3, 29 June 2007
            -----------------------------



            Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
            Copyright (c) 2016, Somebody else
            """.trimIndent()
        val expected =
            listOf(
                "GNU GENERAL PUBLIC LICENSE\nVersion 3, 29 June 2007",
                "Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>\n" +
                    "Copyright (c) 2016, Somebody else",
            )
        assertEquals(expected, paragraphsOf(text))
        assertEquals(emptyList(), paragraphsOf(" \n\n "))
    }
}
