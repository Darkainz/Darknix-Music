package org.darknix.music.domaine

/** Résultat d'une opération qui peut échouer pour une raison à montrer à l'utilisateur. */
sealed interface Outcome<out T> {
    data class Success<out T>(
        val value: T,
    ) : Outcome<T>

    data class Failure(
        val error: MusicError,
    ) : Outcome<Nothing>
}

/** Pannes de la conception, section 8. */
enum class MusicError {
    NO_NETWORK,

    /** Toutes les méthodes d'accès au flux ont échoué, ou le titre est indisponible. */
    STREAM_REFUSED,

    /** La source a répondu de façon inattendue. */
    SOURCE_FAILURE,

    /** Trois titres en échec de suite : inviter à vérifier les mises à jour. */
    TOO_MANY_FAILURES,

    /** Fonction pas encore écrite dans la source. */
    NOT_IMPLEMENTED,

    /** Le moteur audio du système manque (libVLC sous Windows). */
    PLAYER_UNAVAILABLE,
}
