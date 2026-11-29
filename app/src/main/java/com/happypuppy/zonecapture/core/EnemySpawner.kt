package com.happypuppy.zonecapture.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Unified enemy spawner (P2-7 fix) used identically by both initial game start
 * and level progression so TracerEnemy spawns consistently from Level 3+.
 */
object EnemySpawner {

    const val DEFAULT_ORB_RADIUS = 0.4f
    const val DEFAULT_TRACER_RADIUS = 0.3f
    const val TRACER_MIN_LEVEL = 3

    fun spawnForLevel(
        level: Int,
        gridWidth: Int,
        gridHeight: Int,
        difficulty: Difficulty = Difficulty.NORMAL,
    ): List<EnemyState> {
        val safeLevel = level.coerceAtLeast(1)
        val baseOrbCount = 1 + safeLevel
        val orbCount = max(1, (baseOrbCount * difficulty.enemyCountMultiplier).roundToInt())
        val baseSpeed = (0.04f + (safeLevel * 0.008f)) * difficulty.enemySpeedMultiplier

        val minX = 1f + DEFAULT_ORB_RADIUS
        val maxX = (gridWidth - 2).toFloat() - DEFAULT_ORB_RADIUS
        val minY = 1f + DEFAULT_ORB_RADIUS
        val maxY = (gridHeight - 2).toFloat() - DEFAULT_ORB_RADIUS

        val result = ArrayList<EnemyState>(orbCount + if (safeLevel >= TRACER_MIN_LEVEL) 1 else 0)

        for (i in 0 until orbCount) {
            val rawX = gridWidth * 0.25f + (i * gridWidth * 0.5f / orbCount)
            val rawY = gridHeight * 0.5f
            val startX = if (minX <= maxX) rawX.coerceIn(minX, maxX) else gridWidth * 0.5f
            val startY = if (minY <= maxY) rawY.coerceIn(minY, maxY) else gridHeight * 0.5f
            val angleRad = (i * 60 + 30) * (PI / 180.0)

            result.add(
                EnemyState(
                    id = i,
                    type = EnemyType.ORB,
                    position = Vec2f(startX, startY),
                    velocity = Vec2f(
                        x = (cos(angleRad) * baseSpeed).toFloat(),
                        y = (sin(angleRad) * baseSpeed).toFloat(),
                    ),
                    radius = DEFAULT_ORB_RADIUS,
                    targetPosition = null,
                ),
            )
        }

        if (safeLevel >= TRACER_MIN_LEVEL) {
            val tracerMinX = 1f
            val tracerMaxX = (gridWidth - 2).toFloat()
            val tracerMinY = 1f
            val tracerMaxY = (gridHeight - 2).toFloat()
            val tracerX = (gridWidth * 0.5f).coerceIn(tracerMinX, max(tracerMinX, tracerMaxX))
            val tracerY = (gridHeight * 0.3f).coerceIn(tracerMinY, max(tracerMinY, tracerMaxY))

            result.add(
                EnemyState(
                    id = orbCount,
                    type = EnemyType.TRACER,
                    position = Vec2f(tracerX, tracerY),
                    velocity = Vec2f(0.02f * difficulty.enemySpeedMultiplier, 0f),
                    radius = DEFAULT_TRACER_RADIUS,
                    targetPosition = null,
                ),
            )
        }

        return result
    }
}
