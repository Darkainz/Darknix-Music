package org.darknix.music.ui

import kotlinx.coroutines.test.runTest
import org.darknix.music.ui.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LicencesTest {
    @Test
    fun everyLicenceTextShipsWithTheApplication() =
        runTest {
            val titles =
                mapOf(
                    Licence.GPL_3 to "GNU GENERAL PUBLIC LICENSE",
                    Licence.APACHE_2 to "Apache License",
                    Licence.MIT to "Permission is hereby granted",
                    Licence.BSD_2_ZENTUS to "David Crawshaw",
                    Licence.MPL_2 to "Mozilla Public License Version 2.0",
                    Licence.UNICODE_3 to "UNICODE LICENSE V3",
                    Licence.MIT_NAYUKI to "Project Nayuki. (MIT License)",
                    Licence.BSD_3_SKIA to "Copyright (c) 2011 Google Inc.",
                    Licence.BSD_3_WEBP to "Copyright (c) 2010, Google Inc.",
                    Licence.LIBPNG to "PNG Reference Library License version 2",
                    Licence.ZLIB to "Jean-loup Gailly and Mark Adler",
                    Licence.LIBJPEG_TURBO to "libjpeg-turbo Licenses",
                    Licence.MIT_HARFBUZZ to "HarfBuzz is licensed under",
                    Licence.MIT_EXPAT to "Expat maintainers",
                    Licence.MIT_LIBFFI to "libffi - Copyright (c)",
                    Licence.MIT_D3D12MA to "Advanced Micro Devices, Inc.",
                    Licence.GPL_2_CLASSPATH to "\"CLASSPATH\" EXCEPTION TO THE GPL",
                )
            assertEquals(Licence.entries.filter { it.file != null }.toSet(), titles.keys)
            titles.forEach { (licence, title) ->
                val text = Res.readBytes(licence.file!!).decodeToString()
                assertTrue(title in text, licence.name)
                // Chaque bloc doit tenir sur un écran de télé, pour défiler à la télécommande.
                assertTrue(licenceBlocks(text).all { it.lines().size <= 8 }, licence.name)
            }
        }

    @Test
    fun everyShippedTextBelongsToAListedComponent() {
        val listed = components.map { it.licence }.toSet()
        assertEquals(Licence.entries.toSet(), listed)
    }

    @Test
    fun theQrGeneratorShowsItsOwnNotice() =
        runTest {
            val qr = components.single { "Nayuki" in it.name }
            assertEquals("MIT", qr.licence.label)
            val text = Res.readBytes(qr.licence.file!!).decodeToString()
            assertTrue("Copyright © 2022 Project Nayuki" in text)
            assertFalse("QOS.ch" in text)
        }

    @Test
    fun whatTheWindowsPackageEmbedsIsListed() {
        val windows = components.filter { it.platform == "Windows" }.map { it.name }
        listOf(
            "Skia",
            "libpng",
            "zlib",
            "libjpeg-turbo",
            "HarfBuzz",
            "Expat",
            "libwebp",
            "Wuffs",
            "SPIRV-Cross",
            "D3D12 Memory Allocator",
            "libffi",
            "OpenJDK",
        ).forEach { part -> assertTrue(windows.any { it.startsWith(part) }, part) }
    }

    @Test
    fun theJpegAcknowledgementIsShown() {
        val jpeg = components.single { it.name.startsWith("libjpeg-turbo") }
        assertTrue("based in part on the work of the Independent JPEG Group" in jpeg.name)
    }

    @Test
    fun noLicenceTextIsMissing() {
        assertEquals(emptyList(), Licence.entries.filter { it.file == null })
    }

    @Test
    fun hardWrappedLinesAreJoinedWithoutChangingAWord() {
        val long = "This line was wrapped by hand because it is far too long for"
        val text = "Title\r\n\r\n  $long\r\n  a narrow screen.\r\nShort\r\nlines stay.\r\n"
        assertEquals(listOf("Title", "$long a narrow screen.\nShort\nlines stay."), licenceBlocks(text))
    }

    @Test
    fun longParagraphsAreCutIntoBlocks() {
        val text = List(20) { "item $it" }.joinToString("\n")
        val blocks = licenceBlocks(text)
        assertEquals(3, blocks.size)
        assertEquals(text, blocks.joinToString("\n"))
    }
}
