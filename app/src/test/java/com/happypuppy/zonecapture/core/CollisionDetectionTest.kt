package com.happypuppy.zonecapture.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollisionDetectionTest {

    @Test
    fun checkSelfCollision_returnsNullWhenTrailIsEmpty() {
        val player = TestFixtures.playerOnTopBorder()

        assertNull(CollisionDetection.checkSelfCollision(player))
    }

    @Test
    fun checkSelfCollision_ignoresLastTwoTrailPoints() {
        val trail = listOf(GridPoint(2, 2), GridPoint(3, 2), GridPoint(4, 2))
        val player = PlayerState(
            position = GridPoint(4, 2),
            direction = Direction.RIGHT,
            isOnBorder = false,
            trail = trail,
        )

        assertNull(CollisionDetection.checkSelfCollision(player))
    }

    @Test
    fun checkSelfCollision_detectsCrossingOlderTrail() {
        val trail = listOf(
            GridPoint(2, 2),
            GridPoint(3, 2),
            GridPoint(4, 2),
            GridPoint(5, 2),
            GridPoint(5, 3),
        )
        val player = PlayerState(
            position = GridPoint(2, 2),
            direction = Direction.LEFT,
            isOnBorder = false,
            trail = trail,
        )

        val hit = CollisionDetection.checkSelfCollision(player)
        assertNotNull(hit)
        assertEquals(CollisionKind.SELF_TRAIL, hit?.kind)
    }

    @Test
    fun checkOrbCollisions_returnsNullWhenTrailIsEmpty() {
        val player = TestFixtures.playerOnTopBorder()
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(3f, 3f), Vec2f(0f, 0f), 0.4f),
        )

        assertNull(CollisionDetection.checkOrbCollisions(player, enemies))
    }

    @Test
    fun checkOrbCollisions_detectsOrbOverlappingTrailCell() {
        val trailPoint = GridPoint(3, 3)
        val player = PlayerState(
            position = GridPoint(4, 3),
            direction = Direction.RIGHT,
            isOnBorder = false,
            trail = listOf(trailPoint),
        )
        val enemies = listOf(
            EnemyState(
                id = 0,
                type = EnemyType.ORB,
                position = Vec2f(trailPoint.x + 0.5f, trailPoint.y + 0.5f),
                velocity = Vec2f(0f, 0f),
                radius = 0.4f,
            ),
        )

        val hit = CollisionDetection.checkOrbCollisions(player, enemies)
        assertEquals(CollisionKind.ORB_TRAIL, hit?.kind)
    }

    @Test
    fun checkOrbCollisions_ignoresOrbFarFromTrail() {
        val player = PlayerState(
            position = GridPoint(2, 2),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(GridPoint(2, 2)),
        )
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(10f, 10f), Vec2f(0f, 0f), 0.4f),
        )

        assertNull(CollisionDetection.checkOrbCollisions(player, enemies))
    }

    @Test
    fun checkTracerCollision_isIgnoredWhenPlayerIsOnBorder() {
        val player = PlayerState(
            position = GridPoint(3, 3),
            direction = Direction.NONE,
            isOnBorder = true,
            trail = emptyList(),
        )
        val enemies = listOf(
            EnemyState(0, EnemyType.TRACER, Vec2f(3f, 3f), Vec2f(0f, 0f), 0.3f),
        )

        assertNull(CollisionDetection.checkTracerCollision(player, enemies))
    }

    @Test
    fun checkTracerCollision_detectsTracerNearPlayerWhileDrawing() {
        val player = PlayerState(
            position = GridPoint(3, 3),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(GridPoint(3, 3)),
        )
        val enemies = listOf(
            EnemyState(0, EnemyType.TRACER, Vec2f(3f, 3f), Vec2f(0f, 0f), 0.3f),
        )

        val hit = CollisionDetection.checkTracerCollision(player, enemies)
        assertEquals(CollisionKind.TRACER_PLAYER, hit?.kind)
    }

    @Test
    fun checkCollisions_prioritizesSelfCollisionOverOthers() {
        val trail = listOf(
            GridPoint(2, 2),
            GridPoint(3, 2),
            GridPoint(4, 2),
            GridPoint(5, 2),
            GridPoint(5, 3),
        )
        val player = PlayerState(
            position = GridPoint(2, 2),
            direction = Direction.LEFT,
            isOnBorder = false,
            trail = trail,
        )
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 2.5f), Vec2f(0f, 0f), 0.4f),
            EnemyState(1, EnemyType.TRACER, Vec2f(2.5f, 2.5f), Vec2f(0f, 0f), 0.3f),
        )

        val hit = CollisionDetection.checkCollisions(player, enemies)
        assertEquals(CollisionKind.SELF_TRAIL, hit?.kind)
    }

    @Test
    fun checkCollisions_prioritizesOrbTrailOverTracerPlayer() {
        val player = PlayerState(
            position = GridPoint(3, 3),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(GridPoint(3, 2), GridPoint(3, 3)),
        )
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(3.5f, 2.5f), Vec2f(0f, 0f), 0.4f),
            EnemyState(1, EnemyType.TRACER, Vec2f(3.5f, 3.5f), Vec2f(0f, 0f), 0.3f),
        )

        val hit = CollisionDetection.checkCollisions(player, enemies)
        assertEquals(CollisionKind.ORB_TRAIL, hit?.kind)
    }

    @Test
    fun isPointInEnemy_returnsTrueWhenCellOverlapsEnemy() {
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(3.5f, 3.5f), Vec2f(0f, 0f), 0.4f),
        )

        assertTrue(CollisionDetection.isPointInEnemy(GridPoint(3, 3), enemies))
        assertFalse(CollisionDetection.isPointInEnemy(GridPoint(10, 10), enemies))
    }

    @Test
    fun computeDangerProximity_returnsZeroWhenTrailEmptyOrOrbFar() {
        val onBorder = TestFixtures.playerOnTopBorder()
        val nearOrb = listOf(EnemyState(0, EnemyType.ORB, Vec2f(4.5f, 1.5f), Vec2f(0f, 0f), 0.4f))
        assertEquals(0f, CollisionDetection.computeDangerProximity(onBorder, nearOrb).intensity, 1e-5f)

        val drawing = PlayerState(GridPoint(2, 2), Direction.DOWN, false, listOf(GridPoint(2, 2)))
        val farOrb = listOf(EnemyState(0, EnemyType.ORB, Vec2f(20f, 20f), Vec2f(0f, 0f), 0.4f))
        assertEquals(0f, CollisionDetection.computeDangerProximity(drawing, farOrb).intensity, 1e-5f)
    }

    @Test
    fun computeDangerProximity_scalesIntensityWithinDangerRadius() {
        val trail = listOf(GridPoint(5, 5))
        val player = PlayerState(GridPoint(5, 5), Direction.DOWN, false, trail)
        val mediumOrb = listOf(EnemyState(0, EnemyType.ORB, Vec2f(7.5f, 5.5f), Vec2f(0f, 0f), 0.4f))
        val veryCloseOrb = listOf(EnemyState(0, EnemyType.ORB, Vec2f(6.5f, 5.5f), Vec2f(0f, 0f), 0.4f))

        val med = CollisionDetection.computeDangerProximity(player, mediumOrb)
        val close = CollisionDetection.computeDangerProximity(player, veryCloseOrb)

        assertTrue("Expected positive danger intensity, got ${med.intensity}", med.intensity > 0f)
        assertTrue("Expected closer orb (${close.intensity}) > medium (${med.intensity})", close.intensity > med.intensity)
        assertTrue(close.intensity <= 1f)
    }

    @Test
    fun computeDangerProximity_ignoresTracerEnemies() {
        val player = PlayerState(GridPoint(5, 5), Direction.DOWN, false, listOf(GridPoint(5, 5)))
        val tracerOnly = listOf(EnemyState(0, EnemyType.TRACER, Vec2f(6.0f, 5.5f), Vec2f(0f, 0f), 0.3f))

        assertEquals(0f, CollisionDetection.computeDangerProximity(player, tracerOnly).intensity, 1e-5f)
    }
}
