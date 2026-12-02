package com.happypuppy.zonecapture.data

import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Difficulty

data class GameSettings(
    val highScore: Int = 0,
    val highestLevel: Int = 1,
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val controlMode: ControlMode = ControlMode.SWIPE,
)

/**
 * Pure-Kotlin key-value persistence interface so GameRepository can be tested
 * deterministically on the JVM without Gdx.app or Android Context.
 */
interface PreferencesStore {
    fun getInt(key: String, defaultValue: Int): Int
    fun putInt(key: String, value: Int)
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun flush()
}
