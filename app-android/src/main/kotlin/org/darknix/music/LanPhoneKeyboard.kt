package org.darknix.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.darknix.music.saisie.PhoneInputServer
import org.darknix.music.saisie.PhonePage
import org.darknix.music.saisie.lanAddresses
import org.darknix.music.ui.PhoneKeyboard
import org.darknix.music.ui.PhoneSession
import org.darknix.music.ui.PhoneTexts

/** La saisie depuis un téléphone, par le petit serveur de saisie-tv sur le réseau local. */
internal object LanPhoneKeyboard : PhoneKeyboard {
    override suspend fun open(
        texts: PhoneTexts,
        onText: (String) -> Unit,
    ): PhoneSession? {
        val address = withContext(Dispatchers.IO) { lanAddresses().firstOrNull() } ?: return null
        val page =
            PhonePage(
                language = texts.language,
                title = texts.title,
                label = texts.label,
                send = texts.send,
                sent = texts.sent,
                refused = texts.refused,
            )
        // Plus de suspension à partir d'ici : une annulation ne peut pas perdre un serveur ouvert.
        val server = PhoneInputServer.start(address, page, onText) ?: return null
        return object : PhoneSession {
            override val address = server.url
            override val qrSize = server.qr.size

            override fun isDark(
                x: Int,
                y: Int,
            ) = server.qr[x, y]

            override fun close() = server.close()
        }
    }
}
