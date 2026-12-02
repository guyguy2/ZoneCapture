package com.happypuppy.zonecapture.data

import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRepositoryTest {

    private class FakePreferencesStore : PreferencesStore {
        val ints = HashMap<String, Int>()
        val booleans = HashMap<String, Boolean>()
        val throwOnReadKeys = HashSet<String>()
        var throwOnAllReads = false
        var throwOnWrite = false
        var flushCount = 0

        override fun getInt(key: String, defaultValue: Int): Int {
            if (throwOnAllReads || key in throwOnReadKeys) {
                throw IllegalStateException("Corrupt int key: $key")
            }
            return ints[key] ?: defaultValue
        }

        override fun putInt(key: String, value: Int) {
            if (throwOnWrite) throw IllegalStateException("Write failure")
            ints[key] = value
        }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean {
            if (throwOnAllReads || key in throwOnReadKeys) {
                throw IllegalStateException("Corrupt boolean key: $key")
            }
            return booleans[key] ?: defaultValue
        }

        override fun putBoolean(key: String, value: Boolean) {
            if (throwOnWrite) throw IllegalStateException("Write failure")
            booleans[key] = value
        }

        override fun flush() {
            if (throwOnWrite) throw IllegalStateException("Flush failure")
            flushCount++
        }
    }

    @Test
    fun loadReturnsSensibleDefaultsOnEmptyStore() {
        val repo = GameRepository(FakePreferencesStore())
        val settings = repo.load()

        assertEquals(0, settings.highScore)
        assertEquals(1, settings.highestLevel)
        assertTrue(settings.soundEnabled)
        assertTrue(settings.musicEnabled)
        assertTrue(settings.hapticsEnabled)
        assertFalse(settings.reducedMotion)
        assertEquals(Difficulty.NORMAL, settings.difficulty)
        assertEquals(ControlMode.SWIPE, settings.controlMode)
    }

    @Test
    fun loadFallsBackGracefullyWhenStoreThrowsOnAllReads() {
        val store = FakePreferencesStore().apply { throwOnAllReads = true }
        val repo = GameRepository(store)

        val settings = repo.load()
        assertEquals(GameSettings(), settings)
    }

    @Test
    fun loadIsolatesCorruptKeyWithoutWipingValidHighScoreAndOtherFields() {
        val store = FakePreferencesStore().apply {
            ints[GameRepository.KEY_HIGH_SCORE] = 12450
            ints[GameRepository.KEY_HIGHEST_LEVEL] = 7
            booleans[GameRepository.KEY_SOUND_ENABLED] = false
            booleans[GameRepository.KEY_MUSIC_ENABLED] = false
            throwOnReadKeys += GameRepository.KEY_DIFFICULTY
            throwOnReadKeys += GameRepository.KEY_CONTROL_MODE
        }
        val repo = GameRepository(store)

        val settings = repo.load()
        assertEquals(12450, settings.highScore)
        assertEquals(7, settings.highestLevel)
        assertFalse(settings.soundEnabled)
        assertFalse(settings.musicEnabled)
        assertEquals(Difficulty.NORMAL, settings.difficulty)
        assertEquals(ControlMode.SWIPE, settings.controlMode)
    }

    @Test
    fun loadClampsNegativeScoresLevelsAndInvalidEnumIds() {
        val store = FakePreferencesStore().apply {
            ints[GameRepository.KEY_HIGH_SCORE] = -500
            ints[GameRepository.KEY_HIGHEST_LEVEL] = 0
            ints[GameRepository.KEY_DIFFICULTY] = 999
            ints[GameRepository.KEY_CONTROL_MODE] = -42
        }
        val repo = GameRepository(store)

        val settings = repo.load()
        assertEquals(0, settings.highScore)
        assertEquals(1, settings.highestLevel)
        assertEquals(Difficulty.NORMAL, settings.difficulty)
        assertEquals(ControlMode.SWIPE, settings.controlMode)
    }

    @Test
    fun recordRunResultIsMonotonicAndReportsIsNewBestAccurately() {
        val store = FakePreferencesStore()
        val repo = GameRepository(store)

        // Zero score when highScore is 0 is not a new best.
        assertFalse(repo.recordRunResult(score = 0, level = 1))
        assertEquals(0, store.flushCount)

        // First positive score beats 0.
        assertTrue(repo.recordRunResult(score = 1500, level = 2))
        assertEquals(1, store.flushCount)
        assertEquals(1500, repo.load().highScore)
        assertEquals(2, repo.load().highestLevel)

        // Equal score is not a new best.
        assertFalse(repo.recordRunResult(score = 1500, level = 2))
        assertEquals(1, store.flushCount)

        // Lower score with higher level still updates highestLevel without lowering highScore.
        assertFalse(repo.recordRunResult(score = 900, level = 4))
        assertEquals(2, store.flushCount)
        assertEquals(1500, repo.load().highScore)
        assertEquals(4, repo.load().highestLevel)

        // Negative run result is clamped and ignored when lower than best.
        assertFalse(repo.recordRunResult(score = -100, level = -3))
        assertEquals(1500, repo.load().highScore)
        assertEquals(4, repo.load().highestLevel)
    }

    @Test
    fun updateSettingsPersistsAllFlagsAndPreservesHighScoreSummary() {
        val store = FakePreferencesStore()
        val repo = GameRepository(store)
        repo.recordRunResult(score = 4200, level = 5)

        val updated = repo.updateSettings {
            it.copy(
                soundEnabled = false,
                musicEnabled = false,
                hapticsEnabled = false,
                reducedMotion = true,
                difficulty = Difficulty.HARD,
                controlMode = ControlMode.DPAD,
            )
        }

        assertEquals(4200, updated.highScore)
        assertEquals(5, updated.highestLevel)
        assertFalse(updated.soundEnabled)
        assertFalse(updated.musicEnabled)
        assertFalse(updated.hapticsEnabled)
        assertTrue(updated.reducedMotion)
        assertEquals(Difficulty.HARD, updated.difficulty)
        assertEquals(ControlMode.DPAD, updated.controlMode)

        val reloaded = repo.load()
        assertEquals(updated, reloaded)
    }

    @Test
    fun saveFailureDoesNotThrowDuringRunOrSettingsUpdate() {
        val store = FakePreferencesStore().apply { throwOnWrite = true }
        val repo = GameRepository(store)

        val isNewBest = repo.recordRunResult(score = 800, level = 3)
        assertTrue(isNewBest)

        val updated = repo.updateSettings { it.copy(soundEnabled = false) }
        assertFalse(updated.soundEnabled)
    }
}
