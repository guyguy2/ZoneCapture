package com.happypuppy.zonecapture.core

import com.happypuppy.zonecapture.core.TestFixtures.withCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneGridTest {

    @Test
    fun init_marksOnlyOuterRingAsBorder() {
        val grid = ZoneGrid(width = 5, height = 4)

        assertEquals(CellType.BORDER, grid.get(0, 0))
        assertEquals(CellType.BORDER, grid.get(4, 0))
        assertEquals(CellType.BORDER, grid.get(0, 3))
        assertEquals(CellType.BORDER, grid.get(4, 3))

        assertEquals(CellType.UNCLAIMED, grid.get(1, 1))
        assertEquals(CellType.UNCLAIMED, grid.get(3, 2))
        assertEquals(0L, grid.version)
    }

    @Test
    fun set_updatesCellAndIncrementsVersionOnlyOnChange() {
        val grid = TestFixtures.smallGrid()
        assertEquals(0L, grid.version)

        assertTrue(grid.set(3, 3, CellType.TRAIL))
        assertEquals(CellType.TRAIL, grid.get(3, 3))
        assertEquals(1L, grid.version)

        // Writing identical cell type is a no-op
        assertFalse(grid.set(3, 3, CellType.TRAIL))
        assertEquals(1L, grid.version)

        // Out-of-bounds write returns false and does not bump version
        assertFalse(grid.set(-1, 2, CellType.CLAIMED))
        assertFalse(grid.set(8, 2, CellType.CLAIMED))
        assertEquals(1L, grid.version)
    }

    @Test
    fun get_outOfBoundsReturnsBorder() {
        val grid = TestFixtures.smallGrid()

        assertEquals(CellType.BORDER, grid.get(-1, 0))
        assertEquals(CellType.BORDER, grid.get(0, -1))
        assertEquals(CellType.BORDER, grid.get(8, 3))
        assertEquals(CellType.BORDER, grid.get(3, 8))
    }

    @Test
    fun getRaw_matchesCellTypeIdAndReturnsBorderForOutOfBounds() {
        val grid = TestFixtures.smallGrid().withCells(GridPoint(2, 2) to CellType.CLAIMED)

        assertEquals(CellType.CLAIMED.id, grid.getRaw(2, 2))
        assertEquals(CellType.UNCLAIMED.id, grid.getRaw(3, 3))
        assertEquals(CellType.BORDER.id, grid.getRaw(-1, 0))
    }

    @Test
    fun clearTrail_resetsOnlyTrailCellsToUnclaimedAndBumpsVersion() {
        val trailPoints = listOf(GridPoint(2, 2), GridPoint(3, 2), GridPoint(4, 2))
        val grid = TestFixtures.smallGrid()
            .withCells(*trailPoints.map { it to CellType.TRAIL }.toTypedArray())
            .withCells(GridPoint(5, 5) to CellType.CLAIMED)
        val versionBefore = grid.version

        grid.clearTrail(trailPoints)

        trailPoints.forEach { assertEquals(CellType.UNCLAIMED, grid.get(it.x, it.y)) }
        assertEquals(CellType.CLAIMED, grid.get(5, 5))
        assertEquals(versionBefore + 1L, grid.version)
    }

    @Test
    fun clearTrail_doesNotBumpVersionWhenNoTrailCellsExist() {
        val grid = TestFixtures.smallGrid()
        val versionBefore = grid.version

        grid.clearTrail(listOf(GridPoint(2, 2)))

        assertEquals(versionBefore, grid.version)
    }

    @Test
    fun isValid_returnsTrueForInBoundsAndFalseForOutOfBounds() {
        val grid = TestFixtures.smallGrid()

        assertTrue(grid.isValid(0, 0))
        assertTrue(grid.isValid(grid.width - 1, grid.height - 1))
        assertFalse(grid.isValid(-1, 0))
        assertFalse(grid.isValid(0, -1))
        assertFalse(grid.isValid(grid.width, 0))
        assertFalse(grid.isValid(0, grid.height))
    }

    @Test
    fun isBorderRing_identifiesOuterRingCoordinates() {
        val grid = TestFixtures.smallGrid()

        assertTrue(grid.isBorderRing(0, 3))
        assertTrue(grid.isBorderRing(3, 0))
        assertTrue(grid.isBorderRing(grid.width - 1, 3))
        assertTrue(grid.isBorderRing(3, grid.height - 1))
        assertFalse(grid.isBorderRing(3, 3))
    }

    @Test
    fun isOnBorder_treatsClaimedAndBorderCellsAsSafe() {
        val grid = TestFixtures.smallGrid()
            .withCells(GridPoint(3, 3) to CellType.CLAIMED, GridPoint(4, 4) to CellType.TRAIL)

        assertTrue(grid.isOnBorder(3, 3))
        assertTrue(grid.isOnBorder(0, 0))
        assertFalse(grid.isOnBorder(2, 2))
        assertFalse(grid.isOnBorder(4, 4))
    }

    @Test
    fun fillInterior_fillsOnlyInteriorAndTracksVersion() {
        val grid = TestFixtures.smallGrid(width = 5, height = 5)
        grid.fillInterior(CellType.CLAIMED)

        assertEquals(CellType.BORDER, grid.get(0, 0))
        assertEquals(9, grid.countInterior(CellType.CLAIMED))
        assertEquals(1L, grid.version)

        // Calling fillInterior with same type again does not bump version
        grid.fillInterior(CellType.CLAIMED)
        assertEquals(1L, grid.version)
    }

    @Test
    fun copy_createsIndependentSnapshotWithMatchingVersion() {
        val grid = TestFixtures.smallGrid().withCells(GridPoint(2, 3) to CellType.CLAIMED)
        val snapshot = grid.copy()

        assertEquals(grid.version, snapshot.version)
        assertEquals(CellType.CLAIMED, snapshot.get(2, 3))

        grid.set(2, 3, CellType.UNCLAIMED)
        assertEquals(CellType.CLAIMED, snapshot.get(2, 3))
    }

    @Test
    fun resetToBorderOnly_clearsInteriorAndBumpsVersion() {
        val grid = TestFixtures.smallGrid().withCells(GridPoint(2, 2) to CellType.CLAIMED)
        val versionBefore = grid.version

        grid.resetToBorderOnly()

        assertEquals(CellType.UNCLAIMED, grid.get(2, 2))
        assertEquals(CellType.BORDER, grid.get(0, 0))
        assertEquals(versionBefore + 1L, grid.version)
    }
}
