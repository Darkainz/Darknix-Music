package org.darknix.music.ui

import kotlinx.coroutines.test.runTest
import org.darknix.music.ui.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
    fun theQrGeneratorDoesNotShowAnotherProjectsCopyright() {
        // La notice de Project Nayuki n'est pas livrée : mieux vaut le dire que montrer celle de SLF4J.
        val qr = components.single { "Nayuki" in it.name }
        assertEquals("MIT", qr.licence.label)
        assertNull(qr.licence.file)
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
