package org.darknix.music.ui

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileSettingsStoreTest {
    private val folder = Files.createTempDirectory("darknix-settings").toFile()
    private val file = File(File(folder, "absent"), "settings.properties")

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    @Test
    fun valuesSurviveARestartEvenWhenTheFolderDidNotExist() {
        assertNull(FileSettingsStore(file).get("language"))

        FileSettingsStore(file).apply {
            set("language", "FRENCH")
            set("quality", "LOW")
        }

        val restarted = FileSettingsStore(file)
        assertEquals("FRENCH", restarted.get("language"))
        assertEquals("LOW", restarted.get("quality"))
    }

    @Test
    fun aDamagedFileIsIgnoredThenReplaced() {
        file.parentFile.mkdirs()
        file.writeText("language=\\uZZZZ")

        val store = FileSettingsStore(file)
        assertNull(store.get("language"))
        store.set("language", "ENGLISH")

        assertEquals("ENGLISH", FileSettingsStore(file).get("language"))
    }

    @Test
    fun anUnwritableFileKeepsTheChoiceForTheSession() {
        // Un fichier à la place du dossier : rien ne peut être créé dessous.
        val blocked = File(folder, "blocked").apply { writeText("") }
        val store = FileSettingsStore(File(blocked, "settings.properties"))

        store.set("language", "FRENCH")

        assertEquals("FRENCH", store.get("language"))
    }
}
