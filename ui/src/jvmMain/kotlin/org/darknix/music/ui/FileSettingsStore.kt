package org.darknix.music.ui

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * Les réglages dans un fichier « clé=valeur », pour le bureau. Un fichier illisible est ignoré ; s'il ne
 * peut pas être écrit, le choix vaut jusqu'à la fermeture.
 */
class FileSettingsStore(
    private val file: File,
) : SettingsStore {
    private val values = read()

    override fun get(key: String): String? = values.getProperty(key)

    override fun set(
        key: String,
        value: String,
    ) {
        values.setProperty(key, value)
        try {
            val folder = file.absoluteFile.parentFile
            folder.mkdirs()
            // Écrit à côté puis renommé : une coupure ne laisse pas un fichier à moitié écrit.
            val draft = File(folder, "${file.name}.tmp")
            draft.outputStream().use { values.store(it, null) }
            Files.move(draft.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            // Gardé en mémoire.
        }
    }

    private fun read(): Properties {
        val read = Properties()
        try {
            if (file.isFile) file.inputStream().use { read.load(it) }
        } catch (_: IOException) {
            return Properties()
        } catch (_: IllegalArgumentException) {
            // Séquence d'échappement abîmée.
            return Properties()
        }
        return read
    }
}
