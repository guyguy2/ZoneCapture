package com.happypuppy.zonecapture.ui

/**
 * Pure-Kotlin startup splash timing and transition controller (zero Android or libGDX imports).
 *
 * Clamps per-frame delta time so cold-start frame spikes never skip the intro,
 * uses a ghost-free two-stage exit (content fades to canvas, then dark backdrop fades
 * to reveal Title), supports immediate tap-to-skip, and honors Reduced Motion.
 */
class StartupSplashController(
    private val fadeInDuration: Float = DEFAULT_FADE_IN_SECONDS,
    private val holdDuration: Float = DEFAULT_HOLD_SECONDS,
    private val fadeOutDuration: Float = DEFAULT_FADE_OUT_SECONDS,
    private val reducedMotionHoldDuration: Float = DEFAULT_REDUCED_MOTION_HOLD_SECONDS,
) {
    private var elapsed: Float = 0f
    private var skipped: Boolean = false
    private var lastReducedMotion: Boolean = false

    val totalDuration: Float
        get() = fadeInDuration + holdDuration + fadeOutDuration

    val isActive: Boolean
        get() {
            if (skipped) return false
            val targetDuration = if (lastReducedMotion) reducedMotionHoldDuration else totalDuration
            return elapsed < targetDuration
        }

    /**
     * True once the dark backdrop begins fading away so the caller can render the
     * underlying Title screen cleanly without overlapping splash foreground content.
     */
    val isRevealingUnderlying: Boolean
        get() {
            if (!isActive || lastReducedMotion || fadeOutDuration <= 0f) return false
            val contentOutEnd = fadeInDuration + holdDuration + fadeOutDuration * 0.5f
            return elapsed >= contentOutEnd
        }

    /**
     * Alpha of the foreground splash artwork and typography.
     */
    val contentAlpha: Float
        get() {
            if (!isActive) return 0f
            if (lastReducedMotion) return 1f
            val holdEnd = fadeInDuration + holdDuration
            val contentOutDuration = fadeOutDuration * 0.5f
            return when {
                elapsed < fadeInDuration && fadeInDuration > 0f ->
                    (elapsed / fadeInDuration).coerceIn(0f, 1f)
                elapsed < holdEnd -> 1f
                contentOutDuration > 0f -> {
                    val outElapsed = elapsed - holdEnd
                    (1f - outElapsed / contentOutDuration).coerceIn(0f, 1f)
                }
                else -> 0f
            }
        }

    /**
     * Alpha of the full-screen #0B1020 canvas backdrop. Stays opaque through fade-in,
     * hold, and foreground fade-out, then fades smoothly to reveal the Title screen.
     */
    val backdropAlpha: Float
        get() {
            if (!isActive) return 0f
            if (lastReducedMotion) return 1f
            val backdropOutStart = fadeInDuration + holdDuration + fadeOutDuration * 0.5f
            val backdropOutDuration = fadeOutDuration * 0.5f
            return when {
                elapsed < backdropOutStart -> 1f
                backdropOutDuration > 0f -> {
                    val outElapsed = elapsed - backdropOutStart
                    (1f - outElapsed / backdropOutDuration).coerceIn(0f, 1f)
                }
                else -> 0f
            }
        }

    val contentScale: Float
        get() {
            if (!isActive || lastReducedMotion) return 1f
            if (fadeInDuration <= 0f || elapsed >= fadeInDuration) return 1f
            val t = (elapsed / fadeInDuration).coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t) * (1f - t)
            return MIN_CONTENT_SCALE + (1f - MIN_CONTENT_SCALE) * eased
        }

    val progress: Float
        get() {
            if (skipped) return 1f
            val visibleDuration = if (lastReducedMotion) {
                reducedMotionHoldDuration
            } else {
                fadeInDuration + holdDuration
            }
            if (visibleDuration <= 0f) return 1f
            return (elapsed / visibleDuration).coerceIn(0f, 1f)
        }

    fun step(rawDt: Float, reducedMotion: Boolean = false) {
        lastReducedMotion = reducedMotion
        if (!isActive) return
        val dt = rawDt.coerceIn(0f, MAX_STEP_DT)
        elapsed += dt
    }

    /**
     * Dismisses the splash screen immediately. Returns true if the splash was active.
     */
    fun skip(): Boolean {
        if (!isActive) return false
        skipped = true
        return true
    }

    companion object {
        const val DEFAULT_FADE_IN_SECONDS = 0.22f
        const val DEFAULT_HOLD_SECONDS = 0.90f
        const val DEFAULT_FADE_OUT_SECONDS = 0.28f
        const val DEFAULT_REDUCED_MOTION_HOLD_SECONDS = 0.95f
        const val MAX_STEP_DT = 0.05f
        const val MIN_CONTENT_SCALE = 0.94f
    }
}
