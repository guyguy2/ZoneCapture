package com.happypuppy.zonecapture.core

import kotlin.math.sqrt

/**
 * Pure-Kotlin collision checks (SELF_TRAIL -> ORB_TRAIL -> TRACER_PLAYER)
 * and danger-proximity detection when an OrbEnemy approaches an active trail.
 */
object CollisionDetection {

    const val DANGER_RADIUS_CELLS = 4.0f
    private const val CELL_HALF_EXTENT = 0.5f

    data class CollisionHit(
        val kind: CollisionKind,
        val impactPoint: Vec2f,
    )

    data class DangerReading(
        val minOrbDistance: Float,
        val intensity: Float,
    )

    fun checkCollisions(
        player: PlayerState,
        enemies: List<EnemyState>,
    ): CollisionHit? {
        checkSelfCollision(player)?.let { return it }
        checkOrbCollisions(player, enemies)?.let { return it }
        checkTracerCollision(player, enemies)?.let { return it }
        return null
    }

    fun checkSelfCollision(player: PlayerState): CollisionHit? {
        val trail = player.trail
        if (trail.size <= 2) return null

        val limit = trail.size - 2
        val pos = player.position
        for (i in 0 until limit) {
            if (trail[i] == pos) {
                return CollisionHit(
                    kind = CollisionKind.SELF_TRAIL,
                    impactPoint = Vec2f(pos.x + CELL_HALF_EXTENT, pos.y + CELL_HALF_EXTENT),
                )
            }
        }
        return null
    }

    fun checkOrbCollisions(
        player: PlayerState,
        enemies: List<EnemyState>,
    ): CollisionHit? {
        val trail = player.trail
        if (trail.isEmpty()) return null

        for (enemy in enemies) {
            if (enemy.type != EnemyType.ORB) continue
            for (trailPoint in trail) {
                if (isEnemyTouchingCell(enemy, trailPoint)) {
                    return CollisionHit(
                        kind = CollisionKind.ORB_TRAIL,
                        impactPoint = enemy.position,
                    )
                }
            }
        }
        return null
    }

    fun checkTracerCollision(
        player: PlayerState,
        enemies: List<EnemyState>,
    ): CollisionHit? {
        if (player.isOnBorder) return null

        val playerCenterX = player.position.x + CELL_HALF_EXTENT
        val playerCenterY = player.position.y + CELL_HALF_EXTENT

        for (enemy in enemies) {
            if (enemy.type != EnemyType.TRACER) continue
            val dx = enemy.position.x - playerCenterX
            val dy = enemy.position.y - playerCenterY
            val distance = sqrt(dx * dx + dy * dy)
            if (distance < enemy.radius + CELL_HALF_EXTENT) {
                return CollisionHit(
                    kind = CollisionKind.TRACER_PLAYER,
                    impactPoint = enemy.position,
                )
            }
        }
        return null
    }

    fun isEnemyTouchingCell(enemy: EnemyState, cellPoint: GridPoint): Boolean {
        val cellCenterX = cellPoint.x + CELL_HALF_EXTENT
        val cellCenterY = cellPoint.y + CELL_HALF_EXTENT
        val dx = enemy.position.x - cellCenterX
        val dy = enemy.position.y - cellCenterY
        val distance = sqrt(dx * dx + dy * dy)
        return distance < enemy.radius + CELL_HALF_EXTENT
    }

    fun isPointInEnemy(point: GridPoint, enemies: List<EnemyState>): Boolean {
        for (enemy in enemies) {
            if (isEnemyTouchingCell(enemy, point)) return true
        }
        return false
    }

    fun computeDangerProximity(
        player: PlayerState,
        enemies: List<EnemyState>,
        dangerRadius: Float = DANGER_RADIUS_CELLS,
    ): DangerReading {
        val trail = player.trail
        if (trail.isEmpty() || enemies.isEmpty()) {
            return DangerReading(minOrbDistance = Float.MAX_VALUE, intensity = 0f)
        }

        var minDist = Float.MAX_VALUE
        var hitThreshold = 0.9f

        for (enemy in enemies) {
            if (enemy.type != EnemyType.ORB) continue
            for (cell in trail) {
                val dx = enemy.position.x - (cell.x + CELL_HALF_EXTENT)
                val dy = enemy.position.y - (cell.y + CELL_HALF_EXTENT)
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < minDist) {
                    minDist = dist
                    hitThreshold = enemy.radius + CELL_HALF_EXTENT
                }
            }
        }

        if (minDist >= dangerRadius) {
            return DangerReading(minOrbDistance = minDist, intensity = 0f)
        }

        val span = (dangerRadius - hitThreshold).coerceAtLeast(0.1f)
        val intensity = ((dangerRadius - minDist) / span).coerceIn(0f, 1f)
        return DangerReading(minOrbDistance = minDist, intensity = intensity)
    }
}
