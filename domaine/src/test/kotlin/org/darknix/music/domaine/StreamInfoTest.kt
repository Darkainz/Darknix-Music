package org.darknix.music.domaine

import kotlin.test.Test
import kotlin.test.assertFalse

class StreamInfoTest {
    @Test
    fun toStringHidesTheSignedUrlAndHeaders() {
        val text = StreamInfo("https://secret", "audio/webm", mapOf("Cookie" to "jeton")).toString()

        assertFalse("secret" in text)
        assertFalse("jeton" in text)
    }
}
