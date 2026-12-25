package org.darknix.music.paroles

import org.darknix.music.domaine.Lyrics
import org.darknix.music.domaine.Outcome
import org.darknix.music.domaine.Track

interface LyricsProvider {
    /** Un succès avec null signifie qu'il n'existe pas de paroles : ce n'est pas une erreur. */
    suspend fun find(track: Track): Outcome<Lyrics?>
}
