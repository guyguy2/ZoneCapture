package com.happypuppy.zonecapture

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import com.happypuppy.zonecapture.data.PreferencesStore

class AndroidPreferencesStore(
    private val prefName: String = "zonecapture_prefs",
) : PreferencesStore {
    private val prefs: Preferences by lazy { Gdx.app.getPreferences(prefName) }

    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInteger(key, defaultValue)

    override fun putInt(key: String, value: Int) {
        prefs.putInteger(key, value)
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.putBoolean(key, value)
    }

    override fun flush() {
        prefs.flush()
    }
}
