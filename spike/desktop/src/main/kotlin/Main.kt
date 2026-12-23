// Essai jetable Windows : télécharge un titre puis le joue en entier avec libVLC.
// Arguments : [videoId] [--muet]  (--muet décode sans sortir de son)
import kotlinx.coroutines.runBlocking
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val videoId = args.firstOrNull { !it.startsWith("--") } ?: "dQw4w9WgXcQ"
    val muted = "--muet" in args
    val file = File.createTempFile("darknix", ".audio").apply { deleteOnExit() }
    runBlocking { fetchTrack(videoId, file, ::println) }
    if ("--sans-lecture" in args) exitProcess(0)

    val options = mutableListOf("--no-video", "--quiet")
    if (muted) options += "--aout=dummy"
    val factory = MediaPlayerFactory(*options.toTypedArray())
    val player = factory.mediaPlayers().newMediaPlayer()
    check(player.media().play(file.absolutePath)) { "libVLC refuse le fichier" }

    var last = -1L
    var stalled = 0
    while (true) {
        Thread.sleep(10_000)
        val state = player.status().state().toString()
        val time = player.status().time()
        println("lecture: ${time / 1000}s / ${player.status().length() / 1000}s ($state)")
        if (state == "ENDED" || state == "STOPPED" || state == "ERROR") {
            println(if (state == "ERROR") "ÉCHEC" else "FIN: titre joué jusqu'au bout")
            break
        }
        stalled = if (time == last) stalled + 1 else 0
        if (stalled >= 3) { println("ÉCHEC: lecture bloquée"); break }
        last = time
    }
    player.release()
    factory.release()
    exitProcess(0)
}
