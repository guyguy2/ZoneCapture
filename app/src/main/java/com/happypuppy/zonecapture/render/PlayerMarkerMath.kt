package com.happypuppy.zonecapture.render

import kotlin.math.sin

/**
 * Reusable mutable container for player visibility beacon geometry.
 * Kept allocation-free for per-frame rendering in [BoardRenderer].
 */
class PlayerMarkerMetrics {
    var edgeProximity: Float = 0f
    var isOnOuterEdge: Boolean = false
    var isAtCorner: Boolean = false
    var spriteSize: Float = 0f
    var innerBackingRadius: Float = 0f
    var contrastRingRadius: Float = 0f
    var outerRimRadius: Float = 0f
    var outerGlowRadius: Float = 0f
    var outerGlowAlpha: Float = 0f
    var reticleTickInnerRadius: Float = 0f
    var reticleTickOuterRadius: Float = 0f
    var reticleTickWidth: Float = 0f
    var reticleTickAlpha: Float = 0f

    val maxVisualRadius: Float
        get() = maxOf(outerGlowRadius, reticleTickOuterRadius)
}

/**
 * Pure-Kotlin geometry and edge-proximity math for the high-contrast player marker.
 * Free of libGDX and Android dependencies so JVM unit tests run deterministically.
 */
object PlayerMarkerMath {
    const val SPRITE_SCALE = 2.60f
    const val INNER_BACKING_SCALE = 1.06f
    const val CONTRAST_RING_SCALE = 1.28f
    const val OUTER_RIM_SCALE = 1.44f
    const val BASE_GLOW_SCALE = 1.72f
    const val EDGE_GLOW_BOOST = 0.24f

    fun edgeProximity(gridX: Int, gridY: Int, gridWidth: Int, gridHeight: Int): Float {
        val distX = minOf(gridX, (gridWidth - 1) - gridX).coerceAtLeast(0)
        val distY = minOf(gridY, (gridHeight - 1) - gridY).coerceAtLeast(0)
        return when (minOf(distX, distY)) {
            0 -> 1.0f
            1 -> 0.65f
            2 -> 0.35f
            else -> 0.0f
        }
    }

    fun isAtCorner(gridX: Int, gridY: Int, gridWidth: Int, gridHeight: Int): Boolean =
        (gridX == 0 || gridX == gridWidth - 1) && (gridY == 0 || gridY == gridHeight - 1)

    fun fillMetrics(
        out: PlayerMarkerMetrics,
        cellSize: Float,
        gridX: Int,
        gridY: Int,
        gridWidth: Int,
        gridHeight: Int,
        dangerProximity: Float,
        elapsedTime: Float,
        reducedMotion: Boolean,
    ): PlayerMarkerMetrics {
        val prox = edgeProximity(gridX, gridY, gridWidth, gridHeight)
        val danger = dangerProximity.coerceIn(0f, 1f)
        val pulse = if (reducedMotion) 1f else 0.94f + 0.08f * sin(elapsedTime * 7.5f)

        out.edgeProximity = prox
        out.isOnOuterEdge = prox >= 1.0f
        out.isAtCorner = isAtCorner(gridX, gridY, gridWidth, gridHeight)
        out.spriteSize = cellSize * SPRITE_SCALE
        out.innerBackingRadius = cellSize * INNER_BACKING_SCALE
        out.contrastRingRadius = cellSize * CONTRAST_RING_SCALE
        out.outerRimRadius = cellSize * OUTER_RIM_SCALE
        out.outerGlowRadius = cellSize * (BASE_GLOW_SCALE + EDGE_GLOW_BOOST * prox) * pulse
        out.outerGlowAlpha = (0.24f + 0.24f * prox + 0.16f * danger).coerceIn(0f, 0.72f)
        out.reticleTickInnerRadius = out.outerRimRadius + cellSize * 0.06f
        out.reticleTickOuterRadius = out.outerRimRadius + cellSize * (0.28f + 0.14f * prox)
        out.reticleTickWidth = (cellSize * 0.20f).coerceAtLeast(2.0f)
        out.reticleTickAlpha = (0.55f + 0.45f * prox).coerceIn(0f, 1f)
        return out
    }
}
