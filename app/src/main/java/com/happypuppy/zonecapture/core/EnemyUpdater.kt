package com.happypuppy.zonecapture.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Fixed-timestep enemy movement, wall/claimed bouncing, clamping, and trail chasing.
 */
object EnemyUpdater {

    const val TRACER_PATROL_SPEED = 0.02f
    const val TRACER_CHASE_SPEED = 0.03f

    fun updateEnemies(
        grid: ZoneGrid,
        player: PlayerState,
        enemies: List<EnemyState>,
        dt: Float,
    ): List<EnemyState> {
        if (enemies.isEmpty()) return enemies
        return enemies.map { enemy ->
            when (enemy.type) {
                EnemyType.ORB -> updateOrb(grid, enemy, dt)
                EnemyType.TRACER -> updateTracer(grid, player, enemy, dt)
            }
        }
    }

    private fun updateOrb(
        grid: ZoneGrid,
        enemy: EnemyState,
        dt: Float,
    ): EnemyState {
        val speed = sqrt(enemy.velocity.x * enemy.velocity.x + enemy.velocity.y * enemy.velocity.y)
        val scale = dt * 60f
        val newX = enemy.position.x + enemy.velocity.x * scale
        val newY = enemy.position.y + enemy.velocity.y * scale

        var newVelX = enemy.velocity.x
        var newVelY = enemy.velocity.y

        val leftCell = grid.get((newX - enemy.radius).toInt(), newY.toInt())
        val rightCell = grid.get((newX + enemy.radius).toInt(), newY.toInt())

        if (newX - enemy.radius <= 1f || leftCell == CellType.CLAIMED || leftCell == CellType.BORDER) {
            newVelX = abs(enemy.velocity.x)
        } else if (newX + enemy.radius >= grid.width - 2 || rightCell == CellType.CLAIMED || rightCell == CellType.BORDER) {
            newVelX = -abs(enemy.velocity.x)
        }

        val topCell = grid.get(newX.toInt(), (newY - enemy.radius).toInt())
        val bottomCell = grid.get(newX.toInt(), (newY + enemy.radius).toInt())

        if (newY - enemy.radius <= 1f || topCell == CellType.CLAIMED || topCell == CellType.BORDER) {
            newVelY = abs(enemy.velocity.y)
        } else if (newY + enemy.radius >= grid.height - 2 || bottomCell == CellType.CLAIMED || bottomCell == CellType.BORDER) {
            newVelY = -abs(enemy.velocity.y)
        }

        val newSpeed = sqrt(newVelX * newVelX + newVelY * newVelY)
        if (newSpeed > 0f && speed > 0f) {
            newVelX = (newVelX / newSpeed) * speed
            newVelY = (newVelY / newSpeed) * speed
        }

        val minX = 1f + enemy.radius
        val maxX = max(minX, (grid.width - 2).toFloat() - enemy.radius)
        val minY = 1f + enemy.radius
        val maxY = max(minY, (grid.height - 2).toFloat() - enemy.radius)

        return enemy.copy(
            position = Vec2f(newX.coerceIn(minX, maxX), newY.coerceIn(minY, maxY)),
            velocity = Vec2f(newVelX, newVelY),
        )
    }

    private fun updateTracer(
        grid: ZoneGrid,
        player: PlayerState,
        enemy: EnemyState,
        dt: Float,
    ): EnemyState {
        val trail = player.trail
        if (trail.isEmpty()) {
            return patrolBorder(grid, enemy, dt)
        }

        val nearestTrailPoint = trail.minByOrNull { pt ->
            val dx = (pt.x + 0.5f) - enemy.position.x
            val dy = (pt.y + 0.5f) - enemy.position.y
            dx * dx + dy * dy
        } ?: return enemy

        val targetX = nearestTrailPoint.x + 0.5f
        val targetY = nearestTrailPoint.y + 0.5f
        val dx = targetX - enemy.position.x
        val dy = targetY - enemy.position.y
        val distance = sqrt(dx * dx + dy * dy)

        if (distance > 0.1f) {
            val velX = (dx / distance) * TRACER_CHASE_SPEED
            val velY = (dy / distance) * TRACER_CHASE_SPEED
            val scale = dt * 60f
            val minX = 1f
            val maxX = max(minX, (grid.width - 2).toFloat())
            val minY = 1f
            val maxY = max(minY, (grid.height - 2).toFloat())

            return enemy.copy(
                position = Vec2f(
                    (enemy.position.x + velX * scale).coerceIn(minX, maxX),
                    (enemy.position.y + velY * scale).coerceIn(minY, maxY),
                ),
                velocity = Vec2f(velX, velY),
                targetPosition = nearestTrailPoint,
            )
        }

        return enemy.copy(targetPosition = nearestTrailPoint)
    }

    private fun patrolBorder(
        grid: ZoneGrid,
        enemy: EnemyState,
        dt: Float,
    ): EnemyState {
        var newVelX = enemy.velocity.x
        var newVelY = enemy.velocity.y

        if (newVelX == 0f && newVelY == 0f) {
            newVelX = TRACER_PATROL_SPEED
        }

        val scale = dt * 60f
        val newX = enemy.position.x + newVelX * scale
        val newY = enemy.position.y + newVelY * scale

        if (newX <= 1f || newX >= grid.width - 2) {
            newVelX = -newVelX
        }
        if (newY <= 1f || newY >= grid.height - 2) {
            newVelY = -newVelY
        }

        val minX = 1f
        val maxX = max(minX, (grid.width - 2).toFloat())
        val minY = 1f
        val maxY = max(minY, (grid.height - 2).toFloat())

        return enemy.copy(
            position = Vec2f(newX.coerceIn(minX, maxX), newY.coerceIn(minY, maxY)),
            velocity = Vec2f(newVelX, newVelY),
            targetPosition = null,
        )
    }
}
