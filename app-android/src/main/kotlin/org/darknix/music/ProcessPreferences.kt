package org.darknix.music

import android.content.Context
import android.content.SharedPreferences
import org.darknix.music.ui.Preferences
import org.darknix.music.ui.SettingsStore

/** Les réglages du processus, partagés par le service et l'écran. À n'appeler que sur le fil principal. */
internal object ProcessPreferences {
    private var preferences: Preferences? = null

    fun get(context: Context): Preferences {
        preferences?.let { return it }
        val file = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        return Preferences(SharedPreferencesStore(file)).also { preferences = it }
    }
}

private class SharedPreferencesStore(
    private val file: SharedPreferences,
) : SettingsStore {
    override fun get(key: String): String? = file.getString(key, null)

    override fun set(
        key: String,
        value: String,
    ) {
        file.edit().putString(key, value).apply()
    }
}
