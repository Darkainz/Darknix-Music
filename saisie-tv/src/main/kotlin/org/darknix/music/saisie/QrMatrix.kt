package org.darknix.music.saisie

import io.nayuki.qrcodegen.QrCode

/**
 * Les modules d'un QR code, à dessiner en noir sur blanc avec une marge blanche de quatre modules, qui n'est
 * pas comprise ici.
 */
class QrMatrix internal constructor(
    text: String,
) {
    private val code = QrCode.encodeText(text, QrCode.Ecc.MEDIUM)

    /** Nombre de modules par côté. */
    val size: Int get() = code.size

    /** Vrai pour un module noir ; [x] et [y] vont de 0 à `size - 1`. */
    operator fun get(
        x: Int,
        y: Int,
    ): Boolean = code.getModule(x, y)
}
