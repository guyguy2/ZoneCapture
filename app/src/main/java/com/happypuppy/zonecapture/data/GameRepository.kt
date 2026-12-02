package com.happypuppy.zonecapture.data

import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Difficulty

/**
 * Corruption-safe settings and high-score repository.
 * Isolates per-key read failures so one corrupted preference never wipes valid
 * high-score or settings fields, and enforces monotonic score/level updates.
 */
class GameRepository(
    private val store: PreferencesStore,
) {
    private val lock = Any()

    fun load(): GameSettings = synchronized(lock) {
        GameSettings(
            highScore = safeGetInt(KEY_HIGH_SCORE, 0).coerceAtLeast(0),
            highestLevel = safeGetInt(KEY_HIGHEST_LEVEL, 1).coerceAtLeast(1),
            soundEnabled = safeGetBoolean(KEY_SOUND_ENABLED, true),
            musicEnabled = safeGetBoolean(KEY_MUSIC_ENABLED, true),
            hapticsEnabled = safeGetBoolean(KEY_HAPTICS_ENABLED, true),
            reducedMotion = safeGetBoolean(KEY_REDUCED_MOTION, false),
            difficulty = Difficulty.fromId(safeGetInt(KEY_DIFFICULTY, Difficulty.NORMAL.id)),
            controlMode = ControlMode.fromId(safeGetInt(KEY_CONTROL_MODE, ControlMode.SWIPE.id)),
        )
    }

    fun recordRunResult(score: Int, level: Int): Boolean = synchronized(lock) {
        val current = load()
        val safeScore = score.coerceAtLeast(0)
        val safeLevel = level.coerceAtLeast(1)
        val isNewBest = safeScore > current.highScore
        val nextHighScore = maxOf(current.highScore, safeScore)
        val nextHighestLevel = maxOf(current.highestLevel, safeLevel)
        if (nextHighScore != current.highScore || nextHighestLevel != current.highestLevel) {
            save(
                current.copy(
                    highScore = nextHighScore,
                    highestLevel = nextHighestLevel,
                )
            )
        }
        isNewBest
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings): GameSettings = synchronized(lock) {
        val current = load()
        val updated = transform(current).let { s ->
            s.copy(
                highScore = s.highScore.coerceAtLeast(0),
                highestLevel = s.highestLevel.coerceAtLeast(1),
            )
        }
        save(updated)
        updated
    }

    private fun safeGetInt(key: String, defaultValue: Int): Int {
        return try {
            store.getInt(key, defaultValue)
        } catch (_: Throwable) {
            defaultValue
        }
    }

    private fun safeGetBoolean(key: String, defaultValue: Boolean): Boolean {
        return try {
            store.getBoolean(key, defaultValue)
        } catch (_: Throwable) {
            defaultValue
        }
    }

    private fun save(settings: GameSettings) {
        try {
            store.putInt(KEY_HIGH_SCORE, settings.highScore)
            store.putInt(KEY_HIGHEST_LEVEL, settings.highestLevel)
            store.putBoolean(KEY_SOUND_ENABLED, settings.soundEnabled)
            store.putBoolean(KEY_MUSIC_ENABLED, settings.musicEnabled)
            store.putBoolean(KEY_HAPTICS_ENABLED, settings.hapticsEnabled)
            store.putBoolean(KEY_REDUCED_MOTION, settings.reducedMotion)
            store.putInt(KEY_DIFFICULTY, settings.difficulty.id)
            store.putInt(KEY_CONTROL_MODE, settings.controlMode.id)
            store.flush()
        } catch (_: Throwable) {
            // Preserve gameplay resilience if underlying storage fails.
        }
    }

    companion object {
        const val KEY_HIGH_SCORE = "high_score"
        const val KEY_HIGHEST_LEVEL = "highest_level"
        const val KEY_SOUND_ENABLED = "sound_enabled"
        const val KEY_MUSIC_ENABLED = "music_enabled"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        const val KEY_REDUCED_MOTION = "reduced_motion"
        const val KEY_DIFFICULTY = "difficulty"
        const val KEY_CONTROL_MODE = "control_mode"
    }
}
