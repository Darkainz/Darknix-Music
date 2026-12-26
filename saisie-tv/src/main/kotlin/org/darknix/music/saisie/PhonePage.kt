package org.darknix.music.saisie

/** Les textes de la page ouverte sur le téléphone, fournis par l'appelant dans la langue de l'application. */
class PhonePage(
    /** Code de langue, « fr » ou « en ». */
    val language: String,
    val title: String,
    /** Libellé du champ de texte. */
    val label: String,
    val send: String,
    /** Confirmation après l'envoi. */
    val sent: String,
    /** Texte vide, trop long ou illisible. */
    val refused: String,
)

/** La page de saisie. Sans adresse d'envoi, le formulaire revient à la sienne, qui porte le code. */
internal fun PhonePage.form(isRefused: Boolean = false): String {
    val notice = if (isRefused) "<p role=\"alert\">${refused.escaped()}</p>" else ""
    return document(
        notice +
            "<form method=\"post\" accept-charset=\"utf-8\">" +
            "<label for=\"t\">${label.escaped()}</label>" +
            "<input id=\"t\" name=\"t\" type=\"text\" maxlength=\"$MAX_CHARACTERS\" required autofocus " +
            "autocomplete=\"off\">" +
            "<button type=\"submit\">${send.escaped()}</button>" +
            "</form>",
    )
}

/** La confirmation ; le texte reçu n'y est pas répété. */
internal fun PhonePage.confirmation(): String = document("<p role=\"status\">${sent.escaped()}</p>")

private fun PhonePage.document(body: String): String =
    "<!DOCTYPE html><html lang=\"${language.escaped()}\"><head><meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<title>${title.escaped()}</title><style>$STYLE</style></head>" +
        "<body><h1>${title.escaped()}</h1>$body</body></html>"

private fun String.escaped() =
    replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

private const val STYLE =
    "body{font-family:sans-serif;margin:24px;background:#111;color:#eee}" +
        "input,button{display:block;box-sizing:border-box;width:100%;margin-top:12px;padding:14px;font-size:18px}"

/** Longueur maximale du texte reçu. */
internal const val MAX_CHARACTERS = 200
