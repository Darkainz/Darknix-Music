package org.darknix.music.bibliotheque

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.darknix.music.domaine.Album
import org.darknix.music.domaine.Artist
import org.darknix.music.domaine.Track
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class LibraryTest {
    private val directory: File = Files.createTempDirectory("bibliotheque").toFile()
    private val file = File(directory, "library.db")
    private val opened = mutableListOf<AutoCloseable>()

    @AfterTest
    fun cleanUp() {
        opened.forEach { it.close() }
        directory.deleteRecursively()
    }

    private fun open(at: File = file): Library = assertNotNull(openLibrary(at)).also { opened += it as AutoCloseable }

    private fun track(
        id: String,
        title: String = "Titre $id",
    ) = Track(id, title, listOf(Artist("a-$id", "Artiste $id")), duration = 200.seconds)

    private fun <T> sql(
        query: String,
        at: File = file,
        read: (java.sql.ResultSet) -> T,
    ): T =
        DriverManager.getConnection("jdbc:sqlite:${at.path}").use { connection ->
            connection.createStatement().use { statement -> statement.executeQuery(query).use(read) }
        }

    private fun execute(statement: String) {
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { connection ->
            connection.createStatement().use { it.execute(statement) }
        }
    }

    private fun count(table: String) =
        sql("SELECT count(*) FROM $table") {
            it.next()
            it.getInt(1)
        }

    private fun asideFiles() =
        directory
            .list()
            .orEmpty()
            .filter { ".abimee-" in it }
            .sorted()

    @Test
    fun `everything survives a reopening`() =
        runBlocking {
            val full =
                Track(
                    id = "t1",
                    title = "Titre",
                    artists = listOf(Artist("a1", "Une", "https://img/a1"), Artist(null, "Deux, Trois")),
                    album = Album(null, "Album", artworkUrl = "https://img/al"),
                    duration = 201.seconds,
                    artworkUrl = "https://img/t1",
                )
            val bare = Track("t2", "Sans rien", emptyList())
            val first = open()
            first.setFavorite(full, true)
            val playlist = first.createPlaylist("Route")
            first.addToPlaylist(playlist.id, full)
            first.addToPlaylist(playlist.id, bare)
            first.addToHistory(bare)
            (first as AutoCloseable).close()

            val again = open()

            assertEquals(listOf(full), again.favorites.first())
            assertEquals(listOf(playlist), again.playlists.first())
            assertEquals(listOf(full, bare), again.playlistTracks(playlist.id).first())
            assertEquals(listOf(bare), again.history.first())
            assertEquals(
                1,
                sql("PRAGMA user_version") {
                    it.next()
                    it.getInt(1)
                },
            )
        }

    @Test
    fun `duplicates keep their place`() =
        runBlocking {
            val library = open()
            val playlist = library.createPlaylist("P")
            listOf("1", "2", "1").forEach {
                library.setFavorite(track(it), true)
                library.addToPlaylist(playlist.id, track(it))
            }

            assertEquals(listOf("2", "1"), library.favorites.first().map { it.id })
            assertEquals(listOf("1", "2"), library.playlistTracks(playlist.id).first().map { it.id })
            assertEquals(2, count("track"))
            assertEquals(2, count("track_artist"))
        }

    @Test
    fun `lists are ordered`() =
        runBlocking {
            val library = open()
            val names = listOf("c", "a", "b")
            names.forEach { library.createPlaylist(it) }
            names.forEach { library.setFavorite(track(it), true) }
            names.forEach { library.addToHistory(track(it)) }
            library.addToHistory(track("c"))

            assertEquals(names, library.playlists.first().map { it.title })
            assertEquals(listOf("b", "a", "c"), library.favorites.first().map { it.id })
            assertEquals(listOf("c", "b", "a"), library.history.first().map { it.id })
        }

    @Test
    fun `history keeps the last hundred tracks`() =
        runBlocking {
            val library = open()
            library.setFavorite(track("0"), true)
            (0..104).forEach { library.addToHistory(track("$it")) }

            val history = library.history.first().map { it.id }

            assertEquals((104 downTo 5).map { "$it" }, history)
            // Le titre « 0 », sorti de l'historique, reste en favori ; les autres sortis sont supprimés.
            assertEquals(101, count("track"))
            assertEquals(101, count("track_artist"))
        }

    @Test
    fun `saving a track again never removes it from its lists`() =
        runBlocking {
            val library = open()
            val playlist = library.createPlaylist("P")
            val known = track("1").copy(album = Album("al", "Album"), artworkUrl = "https://img/1")
            library.setFavorite(known, true)
            library.addToPlaylist(playlist.id, known)

            library.addToHistory(Track("1", "Nouveau titre", emptyList()))

            val expected = listOf(known.copy(title = "Nouveau titre"))
            assertEquals(expected, library.favorites.first())
            assertEquals(expected, library.playlistTracks(playlist.id).first())
        }

    @Test
    fun `deletions cascade and orphan tracks disappear`() =
        runBlocking {
            val library = open()
            val playlist = library.createPlaylist("P")
            library.addToPlaylist(playlist.id, track("only-playlist"))
            library.addToPlaylist(playlist.id, track("favorite"))
            library.addToPlaylist(playlist.id, track("removed"))
            library.setFavorite(track("favorite"), true)
            library.addToHistory(track("played"))

            library.removeFromPlaylist(playlist.id, "removed")
            assertEquals(3, count("track"))

            library.deletePlaylist(playlist.id)
            assertEquals(0, count("playlist_track"))
            assertEquals(2, count("track"))

            library.clearHistory()
            library.setFavorite(track("favorite"), false)
            assertEquals(0, count("track"))
            assertEquals(0, count("track_artist"))
        }

    @Test
    fun `adding to a deleted playlist does nothing`() =
        runBlocking {
            val library = open()
            val playlist = library.createPlaylist("P")
            library.deletePlaylist(playlist.id)

            library.addToPlaylist(playlist.id, track("1"))

            assertEquals(0, count("track"))
        }

    @Test
    fun `lists follow the writes, cascades included`() =
        runBlocking {
            val library = open()
            val playlist = library.createPlaylist("P")
            val seen = Channel<List<String>>(Channel.UNLIMITED)
            val job =
                launch(Dispatchers.Default) {
                    library.playlistTracks(playlist.id).collect { list -> seen.send(list.map { it.id }) }
                }

            suspend fun next() = withTimeout(5.seconds) { seen.receive() }
            assertEquals(emptyList(), next())
            library.addToPlaylist(playlist.id, track("1"))
            assertEquals(listOf("1"), next())
            library.deletePlaylist(playlist.id)
            assertEquals(emptyList(), next())
            job.cancel()
        }

    @Test
    fun `a file that is not a database is moved aside`() =
        runBlocking {
            val garbage = ByteArray(4096) { 7 }
            file.writeBytes(garbage)

            val library = open()
            library.setFavorite(track("1"), true)

            assertEquals(listOf("1"), library.favorites.first().map { it.id })
            assertEquals(listOf("library.db.abimee-1"), asideFiles())
            assertContentEquals(garbage, File(directory, "library.db.abimee-1").readBytes())
        }

    @Test
    fun `a database with damaged pages is moved aside, without overwriting an earlier one`() =
        runBlocking {
            val earlier = File(directory, "library.db.abimee-1").apply { writeText("ancienne") }
            val library = open()
            (0..50).forEach { library.setFavorite(track("$it"), true) }
            (library as AutoCloseable).close()
            // L'en-tête reste juste ; les pages qui suivent la première sont écrasées.
            RandomAccessFile(file, "rw").use {
                it.seek(4096)
                it.write(ByteArray((it.length() - 4096).toInt()) { 0x5A })
            }
            val damaged = file.readBytes()

            assertEquals(emptyList(), open().favorites.first())

            assertEquals("ancienne", earlier.readText())
            assertContentEquals(damaged, File(directory, "library.db.abimee-2").readBytes())
        }

    @Test
    fun `a newer database is left untouched`() {
        (open() as AutoCloseable).close()
        execute("PRAGMA user_version = 2")
        val before = file.readBytes()
        val modified = file.lastModified()

        assertNull(openLibrary(file))

        assertContentEquals(before, file.readBytes())
        assertEquals(modified, file.lastModified())
        assertEquals(listOf("library.db"), directory.list().orEmpty().toList())
    }

    @Test
    fun `an empty file becomes a database`() =
        runBlocking {
            file.createNewFile()

            assertEquals(emptyList(), open().favorites.first())
            assertEquals(emptyList(), asideFiles())
        }

    @Test
    fun `missing directories are created`() =
        runBlocking {
            val library = open(File(directory, "a/b/library.db"))

            assertEquals(emptyList(), library.playlists.first())
        }
}
