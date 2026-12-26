package org.darknix.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** La saisie depuis un téléphone du même réseau, fournie par la plateforme (Android seulement). */
interface PhoneKeyboard {
    /**
     * Ouvre la page ; null sans réseau local. [onText] est appelé une fois au plus, sur n'importe quel fil.
     * Une ouverture annulée ne doit rien laisser ouvert.
     */
    suspend fun open(
        texts: PhoneTexts,
        onText: (String) -> Unit,
    ): PhoneSession?
}

/** Une page ouverte ; [close] la ferme. */
interface PhoneSession : AutoCloseable {
    /** L'adresse que porte le QR code, à taper si le scan échoue. */
    val address: String

    /** Modules par côté du QR code, sans la marge. */
    val qrSize: Int

    /** Vrai pour un module noir ; [x] et [y] vont de 0 à `qrSize - 1`. */
    fun isDark(
        x: Int,
        y: Int,
    ): Boolean
}

/** Les textes de la page du téléphone, dans la langue de l'application. */
data class PhoneTexts(
    val language: String,
    val title: String,
    val label: String,
    val send: String,
    val sent: String,
    val refused: String,
)

/** Ce que l'écran de recherche montre de la saisie par téléphone. */
internal sealed interface PhonePanel {
    data object Opening : PhonePanel

    data object NoNetwork : PhonePanel

    data class Open(
        val session: PhoneSession,
    ) : PhonePanel
}

/**
 * La page n'est ouverte que tant que l'écran qui la montre est visible et l'application au premier plan.
 * La fermeture n'attend pas une recomposition : en arrière-plan, il n'y en a plus. [scope] et les appels
 * sont confinés au fil principal.
 */
internal class PhoneEntry(
    private val keyboard: PhoneKeyboard?,
    private val scope: CoroutineScope,
    private val onText: (String) -> Unit,
) {
    val isAvailable = keyboard != null

    var panel by mutableStateOf<PhonePanel>(PhonePanel.Opening)
        private set

    /** Les textes de la page tant que l'écran est visible. */
    private var shown: PhoneTexts? = null
    private var isForeground = false
    private var job: Job? = null
    private var session: PhoneSession? = null

    fun show(texts: PhoneTexts) {
        shown = texts
        update()
    }

    fun hide() {
        shown = null
        update()
    }

    fun setForeground(foreground: Boolean) {
        isForeground = foreground
        update()
    }

    private fun update() {
        val texts = shown
        if (keyboard != null && texts != null && isForeground) {
            if (job == null) job = scope.launch { serve(keyboard, texts) }
        } else {
            job?.cancel()
            job = null
            closeSession()
            panel = PhonePanel.Opening
        }
    }

    private suspend fun serve(
        keyboard: PhoneKeyboard,
        texts: PhoneTexts,
    ) {
        while (true) {
            // Un texte en retard complète une attente abandonnée : il est sans effet.
            val received = CompletableDeferred<String>()
            val opened = keyboard.open(texts) { received.complete(it) }
            if (opened == null) {
                panel = PhonePanel.NoNetwork
                delay(RETRY_MILLIS)
                continue
            }
            session = opened
            panel = PhonePanel.Open(opened)
            val text = received.await()
            // Le code a servi : la page suivante en aura un autre.
            closeSession()
            panel = PhonePanel.Opening
            onText(text)
            currentCoroutineContext().ensureActive()
        }
    }

    private fun closeSession() {
        session?.close()
        session = null
    }
}

/** Sans réseau local, on regarde de nouveau après ce délai. */
private const val RETRY_MILLIS = 5_000L
