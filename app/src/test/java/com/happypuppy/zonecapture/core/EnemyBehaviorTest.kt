package com.happypuppy.zonecapture.core

import com.happypuppy.zonecapture.core.TestFixtures.withCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class EnemyBehaviorTest {

    private fun assertApprox(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
        assertTrue(
            "Expected $expected ~= $actual (tol=$tolerance)",
            abs(expected - actual) <= tolerance,
        )
    }

    @Test
    fun spawnForLevel_level1HasTwoOrbsAndNoTracer() {
        val enemies = EnemySpawner.spawnForLevel(level = 1, gridWidth = 40, gridHeight = 60)

        assertEquals(2, enemies.size)
        assertTrue(enemies.all { it.type == EnemyType.ORB })
    }

    @Test
    fun spawnForLevel_addsTracerAtLevel3() {
        val enemies = EnemySpawner.spawnForLevel(level = 3, gridWidth = 40, gridHeight = 60)

        val orbs = enemies.filter { it.type == EnemyType.ORB }
        val tracers = enemies.filter { it.type == EnemyType.TRACER }
        assertEquals(4, orbs.size)
        assertEquals(1, tracers.size)
    }

    @Test
    fun spawnForLevel_difficultyEasyHasFewerOrbsThanNormal() {
        val easy = EnemySpawner.spawnForLevel(2, 40, 60, Difficulty.EASY).filter { it.type == EnemyType.ORB }
        val normal = EnemySpawner.spawnForLevel(2, 40, 60, Difficulty.NORMAL).filter { it.type == EnemyType.ORB }

        assertTrue("EASY (${easy.size}) should have fewer orbs than NORMAL (${normal.size})", easy.size < normal.size)
        assertTrue(easy.isNotEmpty())
    }

    @Test
    fun spawnForLevel_difficultyHardHasMoreOrbsThanNormal() {
        val normal = EnemySpawner.spawnForLevel(2, 40, 60, Difficulty.NORMAL).filter { it.type == EnemyType.ORB }
        val hard = EnemySpawner.spawnForLevel(2, 40, 60, Difficulty.HARD).filter { it.type == EnemyType.ORB }

        assertTrue("HARD (${hard.size}) should have more orbs than NORMAL (${normal.size})", hard.size > normal.size)
    }

    @Test
    fun spawnForLevel_difficultyScalesSpeedMonotonically() {
        fun firstOrbSpeed(d: Difficulty): Float {
            val orb = EnemySpawner.spawnForLevel(1, 40, 60, d).first { it.type == EnemyType.ORB }
            return sqrt(orb.velocity.x * orb.velocity.x + orb.velocity.y * orb.velocity.y)
        }

        val easy = firstOrbSpeed(Difficulty.EASY)
        val normal = firstOrbSpeed(Difficulty.NORMAL)
        val hard = firstOrbSpeed(Difficulty.HARD)

        assertTrue("expected EASY ($easy) < NORMAL ($normal)", easy < normal)
        assertTrue("expected NORMAL ($normal) < HARD ($hard)", normal < hard)
    }

    @Test
    fun spawnForLevel_defaultDifficultyMatchesNormal() {
        val default = EnemySpawner.spawnForLevel(level = 2, gridWidth = 40, gridHeight = 60)
        val normal = EnemySpawner.spawnForLevel(level = 2, gridWidth = 40, gridHeight = 60, difficulty = Difficulty.NORMAL)

        assertEquals(normal, default)
    }

    @Test
    fun spawnForLevel_speedScalesWithLevel() {
        val orb1 = EnemySpawner.spawnForLevel(1, 40, 60).first { it.type == EnemyType.ORB }
        val orb5 = EnemySpawner.spawnForLevel(5, 40, 60).first { it.type == EnemyType.ORB }

        val speed1 = sqrt(orb1.velocity.x * orb1.velocity.x + orb1.velocity.y * orb1.velocity.y)
        val speed5 = sqrt(orb5.velocity.x * orb5.velocity.x + orb5.velocity.y * orb5.velocity.y)

        assertTrue("expected level 5 ($speed5) > level 1 ($speed1)", speed5 > speed1)
    }

    @Test
    fun updateEnemies_orbMovesByVelocityInFreeSpace() {
        val grid = TestFixtures.smallGrid(width = 20, height = 20)
        val player = TestFixtures.playerOnTopBorder(20)
        val orb = EnemyState(0, EnemyType.ORB, Vec2f(10f, 10f), Vec2f(0.1f, 0f), 0.4f)

        val updated = EnemyUpdater.updateEnemies(grid, player, listOf(orb), dt = 1f / 60f)
        val moved = updated.single()

        assertApprox(10.1f, moved.position.x)
        assertApprox(10f, moved.position.y)
        assertApprox(0.1f, moved.velocity.x)
        assertApprox(0f, moved.velocity.y)
    }

    @Test
    fun updateEnemies_orbBouncesOffLeftBorder() {
        val grid = TestFixtures.smallGrid(width = 20, height = 20)
        val player = TestFixtures.playerOnTopBorder(20)
        val orb = EnemyState(0, EnemyType.ORB, Vec2f(1.5f, 10f), Vec2f(-0.1f, 0f), 0.4f)

        val moved = EnemyUpdater.updateEnemies(grid, player, listOf(orb), dt = 1f / 60f).single()

        assertTrue("expected positive vx after left-wall bounce, was ${moved.velocity.x}", moved.velocity.x > 0f)
    }

    @Test
    fun updateEnemies_orbBouncesOffClaimedZone() {
        val grid = TestFixtures.smallGrid(width = 20, height = 20)
            .withCells(GridPoint(9, 10) to CellType.CLAIMED)
        val player = TestFixtures.playerOnTopBorder(20)
        val orb = EnemyState(0, EnemyType.ORB, Vec2f(9f, 10f), Vec2f(0.1f, 0f), 0.4f)

        val moved = EnemyUpdater.updateEnemies(grid, player, listOf(orb), dt = 1f / 60f).single()

        assertTrue("expected negative vx after claimed-zone bounce, was ${moved.velocity.x}", moved.velocity.x < 0f)
    }

    @Test
    fun updateEnemies_orbPositionStaysWithinPlayableBounds() {
        val grid = TestFixtures.smallGrid(width = 10, height = 10)
        val player = TestFixtures.playerOnTopBorder(10)
        val orb = EnemyState(0, EnemyType.ORB, Vec2f(7f, 5f), Vec2f(2f, 0f), 0.4f)

        val moved = EnemyUpdater.updateEnemies(grid, player, listOf(orb), dt = 1f / 60f).single()

        val minBound = 1f + orb.radius
        val maxBound = (grid.width - 2).toFloat() - orb.radius
        assertTrue("x ${moved.position.x} out of [$minBound, $maxBound]", moved.position.x in minBound..maxBound)
    }

    @Test
    fun updateEnemies_tracerPatrolsBorderWhenNoTrailExists() {
        val grid = TestFixtures.smallGrid(width = 20, height = 20)
        val player = TestFixtures.playerOnTopBorder(20)
        val tracer = EnemyState(0, EnemyType.TRACER, Vec2f(5f, 5f), Vec2f(0f, 0f), 0.3f)

        val moved = EnemyUpdater.updateEnemies(grid, player, listOf(tracer), dt = 1f / 60f).single()

        assertTrue("expected tracer to gain x velocity, was ${moved.velocity.x}", moved.velocity.x > 0f)
        assertNull(moved.targetPosition)
    }

    @Test
    fun updateEnemies_tracerBouncesInsideBoundsWhenPatrolling() {
        val grid = TestFixtures.smallGrid(width = 10, height = 10)
        val player = TestFixtures.playerOnTopBorder(10)
        val tracer = EnemyState(0, EnemyType.TRACER, Vec2f(8f, 5f), Vec2f(0.2f, 0f), 0.3f)

        val moved = EnemyUpdater.updateEnemies(grid, player, listOf(tracer), dt = 1f / 60f).single()

        assertTrue("expected negative vx after right bound bounce, was ${moved.velocity.x}", moved.velocity.x < 0f)
        assertEquals(8f, moved.position.x, 1e-4f)
    }

    @Test
    fun updateEnemies_tracerMovesTowardsNearestTrailPoint() {
        val trailPoints = listOf(GridPoint(15, 10), GridPoint(15, 11))
        val grid = TestFixtures.smallGrid(width = 20, height = 20)
            .withCells(*trailPoints.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(
            position = trailPoints.last(),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = trailPoints,
        )
        val tracer = EnemyState(0, EnemyType.TRACER, Vec2f(5f, 10f), Vec2f(0f, 0f), 0.3f)

        val moved = EnemyUpdater.updateEnemies(grid, player, listOf(tracer), dt = 1f / 60f).single()

        assertTrue("expected positive vx chasing trail, was ${moved.velocity.x}", moved.velocity.x > 0f)
        assertEquals(GridPoint(15, 10), moved.targetPosition)
    }

    @Test
    fun p27_startNewGameLevel3AndContinueToLevel3ProduceIdenticalEnemies() {
        val directEngine = ZoneCaptureEngine()
        directEngine.startNewGame(Difficulty.NORMAL, level = 3)

        // Drive another engine from level 2 -> LEVEL_COMPLETE -> level 3
        val progressedEngine = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 60f)
        progressedEngine.startNewGame(Difficulty.NORMAL, level = 2)
        // Claim > 75% interior in a deterministic sweep on level 2
        val grid = progressedEngine.grid
        for (y in 1 until grid.height - 1) {
            for (x in 1 until grid.width - 1) {
                if (y < 48) {
                    grid.set(x, y, CellType.CLAIMED)
                }
            }
        }
        // Step 1-cell trail at y=48, x=1..38 -> wait, simpler: step from (20,0) -> (20,1) -> (21,1) -> (21,0)
        // Wait: (20, 1..47) is already CLAIMED, so step DOWN from (20,0) enters (20,1) which is CLAIMED.
        // Instead let's leave row y=1..2 unclaimed at x=19..21 and fill 76% elsewhere:
        grid.resetToBorderOnly()
        for (y in 2 until grid.height - 1) {
            for (x in 1 until grid.width - 1) {
                if (y >= 10) {
                    grid.set(x, y, CellType.CLAIMED)
                }
            }
        }
        progressedEngine.queueDirection(Direction.DOWN)
        progressedEngine.stepFixed() // moves to (20, 1) UNCLAIMED -> starts trail
        progressedEngine.queueDirection(Direction.RIGHT)
        progressedEngine.stepFixed() // moves to (21, 1) UNCLAIMED
        progressedEngine.queueDirection(Direction.DOWN)
        // Wait until (21, 10) or just step up to (21, 0) BORDER
        progressedEngine.queueDirection(Direction.UP) // Wait: turnBuffer holds 2; let's step once then UP
        progressedEngine.stepFixed() // (21, 2)
        progressedEngine.queueDirection(Direction.UP)
        // Easier: reset and leave row y=1 unclaimed, y>=2 claimed across whole width (57/58 = 98%!)
        val cleanEngine = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 60f)
        cleanEngine.startNewGame(Difficulty.NORMAL, level = 2)
        for (y in 2 until cleanEngine.grid.height - 1) {
            for (x in 1 until cleanEngine.grid.width - 1) {
                cleanEngine.grid.set(x, y, CellType.CLAIMED)
            }
        }
        cleanEngine.queueDirection(Direction.DOWN)
        cleanEngine.stepFixed() // (20, 1) TRAIL
        cleanEngine.queueDirection(Direction.RIGHT)
        cleanEngine.stepFixed() // (21, 1) TRAIL
        cleanEngine.queueDirection(Direction.UP)
        cleanEngine.stepFixed() // (21, 0) BORDER -> captures -> LEVEL_COMPLETE!

        assertEquals(GamePhase.LEVEL_COMPLETE, cleanEngine.phase)
        cleanEngine.continueNextLevel()

        assertEquals(3, cleanEngine.level)
        assertEquals(directEngine.enemies, cleanEngine.enemies)
        assertEquals(1, cleanEngine.enemies.count { it.type == EnemyType.TRACER })
    }

    @Test
    fun p27_tracerSpawnsFromLevel3UpwardAcrossAllDifficulties() {
        for (difficulty in Difficulty.entries) {
            assertEquals(0, EnemySpawner.spawnForLevel(1, 40, 60, difficulty).count { it.type == EnemyType.TRACER })
            assertEquals(0, EnemySpawner.spawnForLevel(2, 40, 60, difficulty).count { it.type == EnemyType.TRACER })
            assertEquals(1, EnemySpawner.spawnForLevel(3, 40, 60, difficulty).count { it.type == EnemyType.TRACER })
            assertEquals(1, EnemySpawner.spawnForLevel(5, 40, 60, difficulty).count { it.type == EnemyType.TRACER })
        }
    }
}
