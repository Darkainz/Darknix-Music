package org.darknix.music.bibliotheque

import java.io.File
import java.io.IOException

private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

/** Position de « user_version » dans l'en-tête, sur quatre octets, poids fort en tête. */
private const val USER_VERSION_OFFSET = 60
private const val HEADER_SIZE = 100
private val SIDE_FILES = listOf("-journal", "-wal", "-shm")

internal sealed interface Header {
    /** Pas de fichier, ou fichier vide : la base est à créer. */
    data object Absent : Header

    data object NotADatabase : Header

    data class Database(
        val version: Long,
    ) : Header
}

/** Lit l'en-tête sans ouvrir la base : rien n'est écrit, pas même la reprise d'un journal. */
internal fun File.readHeader(): Header {
    if (!exists() || length() == 0L) return Header.Absent
    val bytes = ByteArray(HEADER_SIZE)
    var read = 0
    inputStream().use { input ->
        while (read < bytes.size) {
            val count = input.read(bytes, read, bytes.size - read)
            if (count < 0) break
            read += count
        }
    }
    if (read < bytes.size || !bytes.copyOf(SQLITE_MAGIC.size).contentEquals(SQLITE_MAGIC)) return Header.NotADatabase
    val version =
        (USER_VERSION_OFFSET until USER_VERSION_OFFSET + Int.SIZE_BYTES).fold(0L) { value, i ->
            (value shl Byte.SIZE_BITS) or (bytes[i].toLong() and 0xFF)
        }
    return Header.Database(version)
}

/**
 * Renomme la base et ses fichiers annexes en « nom.abimee-N » : rien n'est supprimé, et une base neuve peut
 * prendre la place. Lève une exception si la base ne peut pas être déplacée.
 */
internal fun File.moveAside() {
    if (!exists()) return
    val number =
        generateSequence(1) { it + 1 }.first { n ->
            (listOf("") + SIDE_FILES).none { File("$path.abimee-$n$it").exists() }
        }
    val target = File("$path.abimee-$number")
    // Les annexes d'abord : un journal resté là serait rejoué dans la base neuve.
    SIDE_FILES.forEach { suffix ->
        val side = File(path + suffix)
        if (side.exists() && !side.renameTo(File(target.path + suffix))) throw IOException("database not movable")
    }
    if (!renameTo(target)) throw IOException("database not movable")
}
