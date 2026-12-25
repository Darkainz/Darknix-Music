package org.darknix.music.bibliotheque

import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import kotlinx.coroutines.Dispatchers
import org.darknix.music.bibliotheque.db.LibraryDatabase
import java.io.File
import java.util.UUID

private const val DATABASE_NAME = "library.db"

/**
 * La bibliothèque de l'application (Android). Un fichier abîmé est mis de côté et remplacé par une base neuve.
 * Null si la base vient d'une version plus récente de l'application : elle n'est pas modifiée.
 * Accède au disque : à ne pas appeler sur le fil de l'interface.
 */
fun openLibrary(context: Context): Library? {
    val file = context.getDatabasePath(DATABASE_NAME)
    when (val header = file.readHeader()) {
        is Header.Database -> {
            if (header.version > LibraryDatabase.Schema.version) return null
            if (file.isDamaged()) file.moveAside()
        }

        Header.NotADatabase -> file.moveAside()
        Header.Absent -> Unit
    }
    val driver =
        AndroidSqliteDriver(
            schema = LibraryDatabase.Schema,
            context = context.applicationContext,
            name = DATABASE_NAME,
            callback = LibraryCallback(file),
        )
    return SqlLibrary(driver, Dispatchers.IO.limitedParallelism(1)) { UUID.randomUUID().toString() }
}

private class LibraryCallback(
    private val file: File,
) : AndroidSqliteDriver.Callback(LibraryDatabase.Schema) {
    override fun onConfigure(db: SupportSQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    /** Par défaut, Android supprime le fichier. */
    override fun onCorruption(db: SupportSQLiteDatabase) {
        try {
            db.close()
        } catch (_: Exception) {
            // La base est perdue de toute façon : il reste à la mettre de côté.
        }
        file.moveAside()
    }
}

private fun File.isDamaged(): Boolean {
    // Sans ce gestionnaire, Android supprimerait le fichier avant qu'on ait pu le mettre de côté.
    val keepFile = DatabaseErrorHandler { }
    return try {
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE, keepFile).use { database ->
            database.rawQuery("PRAGMA quick_check", null).use { !it.moveToFirst() || it.getString(0) != "ok" }
        }
    } catch (_: SQLiteDatabaseCorruptException) {
        true
    }
}
