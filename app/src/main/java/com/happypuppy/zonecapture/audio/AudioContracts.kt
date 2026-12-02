package com.happypuppy.zonecapture.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.Disposable
import com.badlogic.gdx.utils.TimeUtils
import com.happypuppy.zonecapture.core.SimEvent
import com.happypuppy.zonecapture.data.GameSettings
import kotlin.random.Random

enum class HapticKind {
    TRAIL_START,
    CAPTURE_SMALL,
    CAPTURE_BIG,
    DANGER,
    LIFE_LOST,
    LEVEL_CLEAR,
    UI_TAP,
}

interface HapticDriver {
    fun trigger(kind: HapticKind)
}

object NoOpHapticDriver : HapticDriver {
    override fun trigger(kind: HapticKind) = Unit
}

/**
 * Cooldown-throttled retro-neon SFX manager and haptic feedback controller.
 * Loads lightweight PCM WAV assets from assets/sfx/ and handles mute/pause cleanly.
 */
open class ZoneAudioController(
    protected val hapticDriver: HapticDriver,
) : Disposable {
    protected var soundEnabled: Boolean = true
    protected var musicEnabled: Boolean = true
    protected var hapticsEnabled: Boolean = true

    private val sounds = HashMap<String, Sound>(8)
    private var bgm: Music? = null
    private val lastPlayedMs = HashMap<String, Long>(8)
    private var lastDangerHapticMs: Long = 0L
    private var assetsLoaded: Boolean = false
    private var disposed: Boolean = false

    init {
        ensureLoaded()
    }

    open fun onEvents(events: List<SimEvent>) {
        if (disposed || events.isEmpty()) return
        ensureLoaded()

        var hasGameOver = false
        for (i in events.indices) {
            if (events[i] is SimEvent.GameOver) {
                hasGameOver = true
                break
            }
        }

        for (i in events.indices) {
            when (val event = events[i]) {
                is SimEvent.TrailStarted -> {
                    playSfx(
                        key = KEY_TRAIL_START,
                        volume = 0.48f,
                        pitch = 1f,
                        pitchJitter = 0.04f,
                        cooldownMs = 80L,
                    )
                    triggerHaptic(HapticKind.TRAIL_START)
                }

                is SimEvent.ZoneCaptured -> {
                    val isBigCapture =
                        event.percentGain >= 8 ||
                            event.comboMultiplier > 1f ||
                            event.capturedCells.size > 20
                    if (isBigCapture) {
                        val pitch = (1.0f + (event.comboMultiplier - 1f) * 0.10f).coerceIn(0.95f, 1.35f)
                        playSfx(
                            key = KEY_CAPTURE_BIG,
                            volume = 0.85f,
                            pitch = pitch,
                            pitchJitter = 0.02f,
                            cooldownMs = 70L,
                        )
                    } else {
                        val pitch = (0.94f + event.percentGain.coerceIn(1, 10) * 0.03f).coerceIn(0.85f, 1.35f)
                        playSfx(
                            key = KEY_CAPTURE_SMALL,
                            volume = 0.72f,
                            pitch = pitch,
                            pitchJitter = 0.02f,
                            cooldownMs = 55L,
                        )
                    }
                    val bigHaptic = event.percentGain >= 10 || event.comboMultiplier > 1f
                    triggerHaptic(if (bigHaptic) HapticKind.CAPTURE_BIG else HapticKind.CAPTURE_SMALL)
                }

                is SimEvent.DangerPulse -> {
                    val intensity = event.intensity.coerceIn(0f, 1f)
                    playSfx(
                        key = KEY_DANGER_PULSE,
                        volume = 0.30f + intensity * 0.38f,
                        pitch = 0.92f + intensity * 0.22f,
                        pitchJitter = 0f,
                        cooldownMs = 380L,
                    )
                    if (intensity >= 0.45f) {
                        val now = nowMillis()
                        if (now - lastDangerHapticMs >= 420L) {
                            lastDangerHapticMs = now
                            triggerHaptic(HapticKind.DANGER)
                        }
                    }
                }

                is SimEvent.LifeLost -> {
                    if (!hasGameOver) {
                        playSfx(
                            key = KEY_LIFE_LOST,
                            volume = 0.90f,
                            pitch = 1f,
                            pitchJitter = 0.02f,
                            cooldownMs = 120L,
                        )
                    }
                    triggerHaptic(HapticKind.LIFE_LOST)
                }

                is SimEvent.LevelCleared -> {
                    pauseMusicSafely()
                    playSfx(
                        key = KEY_LEVEL_CLEAR,
                        volume = 0.90f,
                        pitch = 1f,
                        pitchJitter = 0f,
                        cooldownMs = 150L,
                    )
                    triggerHaptic(HapticKind.LEVEL_CLEAR)
                }

                is SimEvent.GameOver -> {
                    pauseMusicSafely()
                    playSfx(
                        key = KEY_GAME_OVER,
                        volume = 0.85f,
                        pitch = 1f,
                        pitchJitter = 0f,
                        cooldownMs = 200L,
                    )
                }

                is SimEvent.DirectionChanged -> Unit
            }
        }
    }

    open fun applySettings(settings: GameSettings) {
        soundEnabled = settings.soundEnabled
        musicEnabled = settings.musicEnabled
        hapticsEnabled = settings.hapticsEnabled
        if (!soundEnabled) {
            stopAllSounds()
        }
        if (!musicEnabled) {
            pauseMusicSafely()
        }
    }

    open fun updateMusic(shouldPlay: Boolean) {
        if (disposed) return
        ensureLoaded()
        val music = bgm ?: return
        val targetPlay = shouldPlay && musicEnabled
        try {
            if (targetPlay) {
                if (!music.isPlaying) {
                    music.play()
                }
            } else if (music.isPlaying) {
                music.pause()
            }
        } catch (_: Throwable) {
            // Ignore audio backend playback exceptions.
        }
    }

    open fun playUiTap() {
        if (disposed) return
        ensureLoaded()
        playSfx(
            key = KEY_UI_TAP,
            volume = 0.55f,
            pitch = 1f,
            pitchJitter = 0.03f,
            cooldownMs = 40L,
        )
        triggerHaptic(HapticKind.UI_TAP)
    }

    open fun onPause() {
        stopAllSounds()
        pauseMusicSafely()
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        stopAllSounds()
        pauseMusicSafely()
        try {
            bgm?.dispose()
        } catch (_: Throwable) {
            // Ignore audio backend teardown exceptions.
        }
        bgm = null
        for (sound in sounds.values) {
            try {
                sound.dispose()
            } catch (_: Throwable) {
                // Ignore audio backend teardown exceptions.
            }
        }
        sounds.clear()
        lastPlayedMs.clear()
    }

    private fun ensureLoaded() {
        if (assetsLoaded || disposed) return
        val files = Gdx.files ?: return
        val audio = Gdx.audio ?: return
        assetsLoaded = true
        for ((key, path) in SFX_PATHS) {
            try {
                val handle = files.internal(path)
                if (handle.exists()) {
                    sounds[key] = audio.newSound(handle)
                }
            } catch (_: Throwable) {
                // Skip unavailable audio handle in non-Android test environments.
            }
        }
        try {
            val musicHandle = files.internal(MUSIC_PATH)
            if (musicHandle.exists()) {
                bgm = audio.newMusic(musicHandle).apply {
                    isLooping = true
                    volume = 0.32f
                }
            }
        } catch (_: Throwable) {
            // Skip unavailable audio handle in non-Android test environments.
        }
    }

    private fun playSfx(
        key: String,
        volume: Float,
        pitch: Float,
        pitchJitter: Float,
        cooldownMs: Long,
    ) {
        if (!soundEnabled || disposed) return
        val sound = sounds[key] ?: return
        val now = nowMillis()
        val prev = lastPlayedMs[key] ?: 0L
        if (now - prev < cooldownMs) return
        lastPlayedMs[key] = now

        val jitteredPitch = if (pitchJitter > 0f) {
            pitch + (Random.nextFloat() * 2f - 1f) * pitchJitter
        } else {
            pitch
        }
        try {
            sound.play(volume.coerceIn(0f, 1f), jitteredPitch.coerceIn(0.5f, 2f), 0f)
        } catch (_: Throwable) {
            // Ignore audio playback errors if backend is paused or unavailable.
        }
    }

    private fun triggerHaptic(kind: HapticKind) {
        if (hapticsEnabled) {
            hapticDriver.trigger(kind)
        }
    }

    private fun pauseMusicSafely() {
        val music = bgm ?: return
        try {
            if (music.isPlaying) {
                music.pause()
            }
        } catch (_: Throwable) {
            // Ignore pause failures on disposed/paused backend.
        }
    }

    private fun stopAllSounds() {
        for (sound in sounds.values) {
            try {
                sound.stop()
            } catch (_: Throwable) {
                // Ignore stop failures on disposed/paused backend.
            }
        }
    }

    private fun nowMillis(): Long =
        if (Gdx.app != null) TimeUtils.millis() else System.currentTimeMillis()

    companion object {
        private const val KEY_TRAIL_START = "trail_start"
        private const val KEY_CAPTURE_SMALL = "capture_small"
        private const val KEY_CAPTURE_BIG = "capture_big"
        private const val KEY_DANGER_PULSE = "danger_pulse"
        private const val KEY_LIFE_LOST = "life_lost"
        private const val KEY_LEVEL_CLEAR = "level_clear"
        private const val KEY_GAME_OVER = "game_over"
        private const val KEY_UI_TAP = "ui_tap"

        private const val MUSIC_PATH = "music/zone_theme.wav"

        private val SFX_PATHS = mapOf(
            KEY_TRAIL_START to "sfx/trail_start.wav",
            KEY_CAPTURE_SMALL to "sfx/capture_small.wav",
            KEY_CAPTURE_BIG to "sfx/capture_big.wav",
            KEY_DANGER_PULSE to "sfx/danger_pulse.wav",
            KEY_LIFE_LOST to "sfx/life_lost.wav",
            KEY_LEVEL_CLEAR to "sfx/level_clear.wav",
            KEY_GAME_OVER to "sfx/game_over.wav",
            KEY_UI_TAP to "sfx/ui_tap.wav",
        )
    }
}
