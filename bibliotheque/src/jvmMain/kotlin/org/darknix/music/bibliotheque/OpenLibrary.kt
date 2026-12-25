package org.darknix.music.bibliotheque

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.Dispatchers
import org.darknix.music.bibliotheque.db.LibraryDatabase
import java.io.File
import java.sql.DriverManager
import java.sql.SQLException
import java.util.Properties
import java.util.UUID

/** Codes principaux de SQLite : base abîmée, et fichier qui n'est pas une base. */
private val DAMAGE_CODES = setOf(11, 26)

/**
 * La bibliothèque enregistrée dans [file] (Windows). Un fichier abîmé est mis de côté et remplacé par une base
 * neuve. Null si la base vient d'une version plus récente de l'application : elle n'est pas modifiée.
 * Accède au disque : à ne pas appeler sur le fil de l'interface.
 */
fun openLibrary(file: File): Library? {
    val path = file.absoluteFile
    path.parentFile.mkdirs()
    when (val header = path.readHeader()) {
        is Header.Database -> {
            if (header.version > LibraryDatabase.Schema.version) return null
            if (path.isDamaged()) path.moveAside()
        }

        Header.NotADatabase -> path.moveAside()
        Header.Absent -> Unit
    }
    val driver =
        JdbcSqliteDriver(
            url = "jdbc:sqlite:${path.path}",
            properties = connectionProperties(),
            // Le pilote crée le schéma ou le migre d'après « user_version ».
            schema = LibraryDatabase.Schema,
        )
    return SqlLibrary(driver, Dispatchers.IO.limitedParallelism(1)) { UUID.randomUUID().toString() }
}

private fun connectionProperties() =
    Properties().apply {
        setProperty("foreign_keys", "true")
        // Une seconde fenêtre de l'application peut tenir la base un instant.
        setProperty("busy_timeout", "5000")
    }

/** Seuls un verdict de « quick_check » ou un refus de SQLite comptent : une base occupée n'est pas abîmée. */
private fun File.isDamaged(): Boolean =
    try {
        DriverManager.getConnection("jdbc:sqlite:$path", connectionProperties()).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("PRAGMA quick_check").use { !it.next() || it.getString(1) != "ok" }
            }
        }
    } catch (e: SQLException) {
        // Le code étendu garde le code principal dans l'octet de poids faible.
        if (e.errorCode and 0xFF !in DAMAGE_CODES) throw e
        true
    }
