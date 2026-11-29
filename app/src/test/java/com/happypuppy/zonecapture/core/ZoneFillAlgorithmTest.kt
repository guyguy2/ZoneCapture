package com.happypuppy.zonecapture.core

import com.happypuppy.zonecapture.core.TestFixtures.withCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneFillAlgorithmTest {

    @Test
    fun calculateZonesToCapture_returnsEmptyWhenNoTrail() {
        val grid = TestFixtures.smallGrid()
        assertTrue(ZoneFillAlgorithm.calculateZonesToCapture(grid, emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun calculateZonesToCapture_capturesEnemyFreeRegion() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 4.5f), Vec2f(0f, 0f), 0.4f),
        )

        val captured = ZoneFillAlgorithm.calculateZonesToCapture(grid, trail, enemies)

        val expectedTop = (1..4).map { GridPoint(it, 1) }.toSet()
        assertEquals(expectedTop, captured)
    }

    @Test
    fun calculateZonesToCapture_capturesNothingWhenAllRegionsContainEnemies() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 1.5f), Vec2f(0f, 0f), 0.4f),
            EnemyState(1, EnemyType.ORB, Vec2f(2.5f, 4.5f), Vec2f(0f, 0f), 0.4f),
        )

        val captured = ZoneFillAlgorithm.calculateZonesToCapture(grid, trail, enemies)

        assertTrue("Expected no capture when both regions have enemies, got $captured", captured.isEmpty())
    }

    @Test
    fun performCapture_marksTrailAndZoneAsClaimedAndUpdatesPercent() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(4, 2), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 4.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies)
        assertNotNull(result)

        trail.forEach { assertEquals(CellType.CLAIMED, grid.get(it.x, it.y)) }
        for (x in 1..4) {
            assertEquals(CellType.CLAIMED, grid.get(x, 1))
        }
        for (y in 3..4) {
            for (x in 1..4) {
                assertEquals(CellType.UNCLAIMED, grid.get(x, y))
            }
        }
        assertTrue(result!!.points > 0)
        assertEquals(50, result.totalPercent)
    }

    @Test
    fun performCapture_scoresTenPerCellWithNoBonusAtOrBelowTwentyCells() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(4, 2), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 4.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies)!!

        // 4 trail + 4 captured = 8 cells => 80 pts at 1.0x
        assertEquals(1.0f, result.comboMultiplier, 1e-5f)
        assertEquals(80, result.points)
    }

    @Test
    fun performCapture_appliesOnePointFiveBonusAboveTwentyCells() {
        val grid = TestFixtures.smallGrid(width = 10, height = 10)
        val trail = (1..8).map { x -> GridPoint(x, 4) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(8, 4), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(4.5f, 6.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies)!!

        // 8 trail + 24 captured = 32 cells => 320 * 1.5 = 480
        assertEquals(1.5f, result.comboMultiplier, 1e-5f)
        assertEquals(480, result.points)
        assertEquals(50, result.totalPercent)
    }

    @Test
    fun performCapture_appliesTwoPointZeroBonusAboveFiftyCells() {
        // 12x12 grid -> interior 10x10. Trail at y=6 (10 cells) captures rows y=1..5 (50 cells) = 60 cells.
        val grid = TestFixtures.smallGrid(width = 12, height = 12)
        val trail = (1..10).map { x -> GridPoint(x, 6) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(10, 6), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(5.5f, 9.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies)!!

        // 60 cells * 10 * 2.0 = 1200
        assertEquals(2.0f, result.comboMultiplier, 1e-5f)
        assertEquals(1200, result.points)
    }

    @Test
    fun performCapture_appliesThreePointZeroBonusAboveHundredCells() {
        // 16x16 grid -> interior 14x14. Trail at y=9 (14 cells) captures rows y=1..8 (112 cells) = 126 cells.
        val grid = TestFixtures.smallGrid(width = 16, height = 16)
        val trail = (1..14).map { x -> GridPoint(x, 9) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(14, 9), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(7.5f, 12.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies)!!

        // 126 cells * 10 * 3.0 = 3780
        assertEquals(3.0f, result.comboMultiplier, 1e-5f)
        assertEquals(3780, result.points)
    }

    @Test
    fun performCapture_withNoTrailReturnsNullAndLeavesGridUntouched() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val player = TestFixtures.playerOnTopBorder(6)
        val versionBefore = grid.version

        val result = ZoneFillAlgorithm.performCapture(grid, player, emptyList())

        assertNull(result)
        assertEquals(versionBefore, grid.version)
        assertEquals(0, ZoneFillAlgorithm.calculatePercentCaptured(grid))
    }

    @Test
    fun performCapture_leavesUnclaimedWhenAllRegionsHaveEnemies() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(4, 2), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 1.5f), Vec2f(0f, 0f), 0.4f),
            EnemyState(1, EnemyType.ORB, Vec2f(2.5f, 4.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies)!!

        assertTrue(result.capturedCells.isEmpty())
        trail.forEach { assertEquals(CellType.CLAIMED, grid.get(it.x, it.y)) }
        for (x in 1..4) {
            assertFalse(grid.get(x, 1) == CellType.CLAIMED)
        }
        for (y in 3..4) {
            for (x in 1..4) {
                assertFalse(grid.get(x, y) == CellType.CLAIMED)
            }
        }
    }

    @Test
    fun performCapture_computesPercentGainAndCentroid() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(4, 2), Direction.RIGHT, isOnBorder = true, trail = trail)
        val enemies = listOf(
            EnemyState(0, EnemyType.ORB, Vec2f(2.5f, 4.5f), Vec2f(0f, 0f), 0.4f),
        )

        val result = ZoneFillAlgorithm.performCapture(grid, player, enemies, previousPercent = 0)!!

        assertEquals(50, result.percentGain)
        assertEquals(50, result.totalPercent)
        assertEquals(4, result.capturedCells.size)
        assertEquals(4, result.trailCells.size)
        // Top row captured is (1,1)..(4,1) -> center (3.0f, 1.5f)
        assertEquals(3.0f, result.center.x, 1e-4f)
        assertEquals(1.5f, result.center.y, 1e-4f)
    }

    @Test
    fun performCapture_bumpsGridVersionForRendererCacheInvalidation() {
        val grid = TestFixtures.smallGrid(width = 6, height = 6)
        val trail = (1..4).map { x -> GridPoint(x, 2) }
        grid.withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = PlayerState(GridPoint(4, 2), Direction.RIGHT, isOnBorder = true, trail = trail)
        val versionBefore = grid.version

        ZoneFillAlgorithm.performCapture(grid, player, emptyList())

        assertTrue(grid.version > versionBefore)
    }
}
