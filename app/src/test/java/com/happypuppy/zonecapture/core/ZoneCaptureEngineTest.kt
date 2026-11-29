package com.happypuppy.zonecapture.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ZoneCaptureEngineTest {

    private fun drainAll(engine: ZoneCaptureEngine): List<SimEvent> {
        val out = mutableListOf<SimEvent>()
        engine.drainEvents(out)
        return out
    }

    @Test
    fun startNewGame_setsPhaseToPlayingForGivenLevel() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL, level = 2)

        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(2, engine.level)
        assertTrue(engine.enemies.isNotEmpty())
        assertEquals(GridPoint(20, 0), engine.player.position)
        assertTrue(engine.player.isOnBorder)
    }

    @Test
    fun pause_onlyTransitionsFromPlaying() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)

        engine.pause()
        assertEquals(GamePhase.PAUSED, engine.phase)

        engine.pause()
        assertEquals(GamePhase.PAUSED, engine.phase)
    }

    @Test
    fun pause_doesNotChangeNonPlayingState() {
        val engine = ZoneCaptureEngine()
        assertEquals(GamePhase.READY, engine.phase)

        engine.pause()
        assertEquals(GamePhase.READY, engine.phase)
    }

    @Test
    fun resume_onlyTransitionsFromPaused() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)
        engine.pause()

        engine.resume()
        assertEquals(GamePhase.PLAYING, engine.phase)

        engine.resume()
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun queueDirection_isIgnoredWhenNotPlaying() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)
        engine.pause()

        engine.queueDirection(Direction.RIGHT)

        assertEquals(Direction.NONE, engine.player.direction)
        assertTrue(drainAll(engine).isEmpty())
    }

    @Test
    fun queueDirection_setsDirectionAndEmitsDirectionChangedEvent() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)

        engine.queueDirection(Direction.RIGHT)

        assertEquals(Direction.RIGHT, engine.player.direction)
        val events = drainAll(engine)
        assertTrue(events.any { it == SimEvent.DirectionChanged(Direction.RIGHT) })
    }

    @Test
    fun queueDirection_doesNotEmitEventWhenDirectionIsUnchanged() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)
        engine.queueDirection(Direction.RIGHT)
        drainAll(engine)

        engine.queueDirection(Direction.RIGHT)

        assertTrue(drainAll(engine).isEmpty())
    }

    @Test
    fun queueDirection_rapidSequenceExecutesBothTurnsAcrossSteps() {
        val engine = ZoneCaptureEngine(width = 12, height = 12, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL)
        drainAll(engine)

        // Rapidly queue RIGHT then DOWN before any fixed tick executes
        engine.queueDirection(Direction.RIGHT)
        engine.queueDirection(Direction.DOWN)

        // Step 1 executes RIGHT: (6, 0) -> (7, 0) and pops DOWN
        engine.stepFixed()
        assertEquals(GridPoint(7, 0), engine.player.position)
        assertEquals(Direction.DOWN, engine.player.direction)

        // Step 2 executes DOWN: (7, 0) -> (7, 1) starting trail
        engine.stepFixed()
        assertEquals(GridPoint(7, 1), engine.player.position)
        assertFalse(engine.player.isOnBorder)

        val events = drainAll(engine)
        assertTrue(events.any { it == SimEvent.DirectionChanged(Direction.RIGHT) })
        assertTrue(events.any { it == SimEvent.DirectionChanged(Direction.DOWN) })
        assertTrue(events.any { it == SimEvent.TrailStarted(GridPoint(7, 1)) })
    }

    @Test
    fun continueNextLevel_resetsGridIncrementsLevelAndResumesPlaying() {
        val engine = ZoneCaptureEngine(width = 10, height = 10, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL, level = 1)
        for (y in 2 until 9) {
            for (x in 1 until 9) {
                engine.grid.set(x, y, CellType.CLAIMED)
            }
        }
        engine.queueDirection(Direction.DOWN)
        engine.stepFixed() // (5, 1)
        engine.queueDirection(Direction.RIGHT)
        engine.stepFixed() // (6, 1)
        engine.queueDirection(Direction.UP)
        engine.stepFixed() // (6, 0) -> LEVEL_COMPLETE

        assertEquals(GamePhase.LEVEL_COMPLETE, engine.phase)
        assertEquals(1, engine.level)

        engine.continueNextLevel()

        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(2, engine.level)
        assertEquals(0, engine.percentCaptured)
        assertEquals(GridPoint(5, 0), engine.player.position)
        assertTrue(engine.enemies.isNotEmpty())
        assertEquals(CellType.UNCLAIMED, engine.grid.get(5, 5))
    }

    @Test
    fun continueNextLevel_isNoOpIfNotLevelComplete() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)

        engine.continueNextLevel()

        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(1, engine.level)
    }

    @Test
    fun resetToReady_returnsLevelOneReadyState() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.HARD, level = 3)
        engine.resetToReady()

        assertEquals(1, engine.level)
        assertEquals(GamePhase.READY, engine.phase)
        assertEquals(3, engine.lives)
        assertEquals(0, engine.score)
        assertEquals(0, engine.percentCaptured)
    }

    @Test
    fun startNewGame_atDifferentLevelsProducesDifferentEnemyCounts() {
        val e1 = ZoneCaptureEngine().apply { startNewGame(Difficulty.NORMAL, level = 1) }
        val e3 = ZoneCaptureEngine().apply { startNewGame(Difficulty.NORMAL, level = 3) }

        assertNotEquals(e1.enemies.size, e3.enemies.size)
        assertTrue(e3.enemies.size > e1.enemies.size)
    }

    @Test
    fun startNewGame_persistsDifficultyOnEngine() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.HARD, level = 1)
        assertEquals(Difficulty.HARD, engine.difficulty)
    }

    @Test
    fun startNewGame_difficultyChangesEnemyCount() {
        val easy = ZoneCaptureEngine().apply { startNewGame(Difficulty.EASY, level = 2) }
        val normal = ZoneCaptureEngine().apply { startNewGame(Difficulty.NORMAL, level = 2) }
        val hard = ZoneCaptureEngine().apply { startNewGame(Difficulty.HARD, level = 2) }

        assertTrue(
            "expected EASY (${easy.enemies.size}) < NORMAL (${normal.enemies.size}) < HARD (${hard.enemies.size})",
            easy.enemies.size < normal.enemies.size && normal.enemies.size < hard.enemies.size,
        )
    }

    @Test
    fun startNewGame_difficultyChangesEnemySpeed() {
        fun firstOrbSpeed(d: Difficulty): Float {
            val engine = ZoneCaptureEngine().apply { startNewGame(d, level = 1) }
            val orb = engine.enemies.first { it.type == EnemyType.ORB }
            return sqrt(orb.velocity.x * orb.velocity.x + orb.velocity.y * orb.velocity.y)
        }

        val easy = firstOrbSpeed(Difficulty.EASY)
        val normal = firstOrbSpeed(Difficulty.NORMAL)
        val hard = firstOrbSpeed(Difficulty.HARD)

        assertTrue("expected EASY ($easy) < NORMAL ($normal)", easy < normal)
        assertTrue("expected NORMAL ($normal) < HARD ($hard)", normal < hard)
    }

    @Test
    fun continueNextLevel_preservesDifficultyAcrossLevelTransition() {
        val engine = ZoneCaptureEngine(width = 10, height = 10, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.HARD, level = 1)
        for (y in 2 until 9) {
            for (x in 1 until 9) {
                engine.grid.set(x, y, CellType.CLAIMED)
            }
        }
        engine.queueDirection(Direction.DOWN)
        engine.stepFixed()
        engine.queueDirection(Direction.RIGHT)
        engine.stepFixed()
        engine.queueDirection(Direction.UP)
        engine.stepFixed()

        assertEquals(GamePhase.LEVEL_COMPLETE, engine.phase)
        engine.continueNextLevel()

        assertEquals(Difficulty.HARD, engine.difficulty)
        assertEquals(2, engine.level)
        val normalRef = ZoneCaptureEngine().apply { startNewGame(Difficulty.NORMAL, level = 2) }
        assertTrue(engine.enemies.size > normalRef.enemies.size)
    }

    @Test
    fun stepFrame_60HzAnd120HzProduceIdenticalWorldProgression() {
        val engine60 = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 26f)
        val engine120 = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 26f)

        engine60.startNewGame(Difficulty.NORMAL, level = 1)
        engine120.startNewGame(Difficulty.NORMAL, level = 1)

        engine60.queueDirection(Direction.DOWN)
        engine120.queueDirection(Direction.DOWN)
        repeat(15) { engine60.stepFrame(1f / 60f) }
        repeat(30) { engine120.stepFrame(1f / 120f) }

        engine60.queueDirection(Direction.RIGHT)
        engine120.queueDirection(Direction.RIGHT)
        repeat(20) { engine60.stepFrame(1f / 60f) }
        repeat(40) { engine120.stepFrame(1f / 120f) }

        engine60.queueDirection(Direction.UP)
        engine120.queueDirection(Direction.UP)
        repeat(25) { engine60.stepFrame(1f / 60f) }
        repeat(50) { engine120.stepFrame(1f / 120f) }

        assertEquals(engine60.player, engine120.player)
        assertEquals(engine60.enemies, engine120.enemies)
        assertEquals(engine60.score, engine120.score)
        assertEquals(engine60.percentCaptured, engine120.percentCaptured)
        assertArrayEquals(engine60.grid.cells, engine120.grid.cells)
    }

    @Test
    fun stepFrame_clampsLargeFrameDeltaToPreventTunneling() {
        val engineA = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 26f)
        val engineB = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 26f)
        engineA.startNewGame(Difficulty.NORMAL, level = 1)
        engineB.startNewGame(Difficulty.NORMAL, level = 1)

        engineA.queueDirection(Direction.RIGHT)
        engineB.queueDirection(Direction.RIGHT)

        // 5-second pause spike must clamp to maxFrameDelta (0.05s = max 3 steps at 60Hz)
        engineA.stepFrame(5.0f)
        engineB.stepFrame(0.05f)

        assertEquals(engineB.player, engineA.player)
        assertEquals(engineB.enemies, engineA.enemies)
    }

    @Test
    fun stepFrame_ignoresNonFiniteAndNegativeDeltasWithoutPoisoningSimulation() {
        val engine = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL, level = 1)
        val startPos = engine.player.position

        engine.queueDirection(Direction.RIGHT)
        engine.stepFrame(Float.NaN)
        engine.stepFrame(Float.POSITIVE_INFINITY)
        engine.stepFrame(-0.5f)
        assertEquals(startPos, engine.player.position)

        engine.stepFrame(1f / 60f)
        assertEquals(GridPoint(startPos.x + 1, startPos.y), engine.player.position)
    }

    @Test
    fun fullCaptureFlow_emitsTrailStartedAndZoneCapturedAndUpdatesScore() {
        val engine = ZoneCaptureEngine(width = 8, height = 8, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL, level = 1)
        drainAll(engine)

        // Player at (4, 0). Step DOWN to (4,1), RIGHT to (5,1), UP to (5,0) -> captures (4,1),(5,1) and possibly right side if enemy-free.
        engine.queueDirection(Direction.DOWN)
        engine.stepFixed()
        engine.queueDirection(Direction.RIGHT)
        engine.stepFixed()
        engine.queueDirection(Direction.UP)
        engine.stepFixed()

        val events = drainAll(engine)
        assertTrue(events.any { it is SimEvent.TrailStarted })
        val captured = events.filterIsInstance<SimEvent.ZoneCaptured>().singleOrNull()
        assertTrue("Expected ZoneCaptured event, got $events", captured != null)
        assertTrue(engine.score > 0)
        assertTrue(engine.percentCaptured > 0)
        assertTrue(engine.player.isOnBorder)
        assertTrue(engine.player.trail.isEmpty())
    }

    @Test
    fun reachingTargetPercent_emitsLevelClearedAndAwardsBonus() {
        val engine = ZoneCaptureEngine(width = 10, height = 10, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL, level = 2)
        for (y in 2 until 9) {
            for (x in 1 until 9) {
                engine.grid.set(x, y, CellType.CLAIMED)
            }
        }
        drainAll(engine)

        engine.queueDirection(Direction.DOWN)
        engine.stepFixed()
        engine.queueDirection(Direction.RIGHT)
        engine.stepFixed()
        engine.queueDirection(Direction.UP)
        engine.stepFixed()

        assertEquals(GamePhase.LEVEL_COMPLETE, engine.phase)
        assertEquals(1000, engine.lastLevelBonus)
        val events = drainAll(engine)
        assertTrue(events.any { it == SimEvent.LevelCleared(clearedLevel = 2, bonusPoints = 1000) })
    }

    @Test
    fun collision_decrementsLivesClearsTrailAndEmitsLifeLost() {
        val engine = ZoneCaptureEngine(width = 10, height = 10, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL, level = 1)
        drainAll(engine)

        // Carve a 2x2 self-intersecting loop: DOWN(5,1) -> RIGHT(6,1) -> DOWN(6,2) -> LEFT(5,2) -> UP(5,1)
        engine.queueDirection(Direction.DOWN)
        engine.stepFixed() // (5, 1)
        engine.queueDirection(Direction.RIGHT)
        engine.stepFixed() // (6, 1)
        engine.queueDirection(Direction.DOWN)
        engine.stepFixed() // (6, 2)
        engine.queueDirection(Direction.LEFT)
        engine.stepFixed() // (5, 2)
        engine.queueDirection(Direction.UP)
        engine.stepFixed() // (5, 1) -> self-trail hit!

        assertEquals(2, engine.lives)
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(GridPoint(5, 0), engine.player.position)
        assertTrue(engine.player.trail.isEmpty())
        assertEquals(CellType.UNCLAIMED, engine.grid.get(5, 1))
        val events = drainAll(engine)
        val lost = events.filterIsInstance<SimEvent.LifeLost>().singleOrNull()
        assertEquals(2, lost?.remainingLives)
        assertEquals(CollisionKind.SELF_TRAIL, lost?.reason)
    }

    @Test
    fun losingAllLives_transitionsToGameOverAndEmitsGameOverWithNewHighScore() {
        val engine = ZoneCaptureEngine(width = 10, height = 10, cellsPerSecond = 60f)
        engine.setHighScoreSummary(highScore = 10, highestLevel = 1)
        engine.startNewGame(Difficulty.NORMAL, level = 1)

        // Capture a small strip at (5,1)-(6,1) first so score > 10
        engine.queueDirection(Direction.DOWN)
        engine.stepFixed()
        engine.queueDirection(Direction.RIGHT)
        engine.stepFixed()
        engine.queueDirection(Direction.UP)
        engine.stepFixed()
        assertTrue(engine.score > 10)
        drainAll(engine)

        // Lose 3 lives via self-collision loop below the claimed (5,1)-(6,1) strip:
        // (5,0) or (6,0) -> step onto (5,1)/(6,1) CLAIMED, then loop (5,2)->(6,2)->(6,3)->(5,3)->(5,2)
        repeat(3) {
            if (engine.player.position.x == 6) {
                engine.queueDirection(Direction.LEFT)
                engine.stepFixed() // move back to (5, 0)
            }
            engine.queueDirection(Direction.DOWN)
            engine.stepFixed() // (5, 1) CLAIMED (still safe)
            engine.stepFixed() // (5, 2) TRAIL
            engine.queueDirection(Direction.RIGHT)
            engine.stepFixed() // (6, 2) TRAIL
            engine.queueDirection(Direction.DOWN)
            engine.stepFixed() // (6, 3) TRAIL
            engine.queueDirection(Direction.LEFT)
            engine.stepFixed() // (5, 3) TRAIL
            engine.queueDirection(Direction.UP)
            engine.stepFixed() // (5, 2) -> SELF_TRAIL hit!
        }

        assertEquals(0, engine.lives)
        assertEquals(GamePhase.GAME_OVER, engine.phase)
        assertEquals(engine.score, engine.highScore)
        val events = drainAll(engine)
        val gameOver = events.filterIsInstance<SimEvent.GameOver>().singleOrNull()
        assertEquals(engine.score, gameOver?.finalScore)
        assertEquals(1, gameOver?.levelReached)
        assertEquals(true, gameOver?.isNewHighScore)
    }

    @Test
    fun dangerProximity_emitsThrottledDangerPulseWhenOrbNearsTrail() {
        val engine = ZoneCaptureEngine(width = 40, height = 60, cellsPerSecond = 60f)
        engine.startNewGame(Difficulty.NORMAL, level = 1)
        // Default orb spawns at y=30 (far from y=1). Walk down to y=28 to get near orb at x~10..20, y=30
        // Or place player near orb: walk RIGHT to x=10? Orbs are at x = 10 and x = 20, y = 30.
        // Player spawns at (20, 0). Walk DOWN 27 steps to (20, 27), distance ~3 cells from orb at (20, 30).
        drainAll(engine)
        engine.queueDirection(Direction.DOWN)
        var sawDangerPulse = false
        repeat(28) {
            engine.stepFixed()
            val events = drainAll(engine)
            if (events.any { it is SimEvent.DangerPulse }) {
                sawDangerPulse = true
            }
        }
        assertTrue("Expected DangerPulse when trail approached orb", sawDangerPulse)
        assertTrue(engine.dangerProximity > 0f)
    }

    @Test
    fun drainEvents_clearsPendingEventsAfterDraining() {
        val engine = ZoneCaptureEngine()
        engine.startNewGame(Difficulty.NORMAL)
        engine.queueDirection(Direction.RIGHT)

        val firstDrain = drainAll(engine)
        val secondDrain = drainAll(engine)

        assertTrue(firstDrain.isNotEmpty())
        assertTrue(secondDrain.isEmpty())
    }

    @Test
    fun setHighScoreSummary_preservesHigherValuesOnly() {
        val engine = ZoneCaptureEngine()
        engine.setHighScoreSummary(highScore = 500, highestLevel = 4)
        engine.setHighScoreSummary(highScore = 200, highestLevel = 2)

        assertEquals(500, engine.highScore)
        assertEquals(4, engine.highestLevel)
    }
}
