package com.happypuppy.zonecapture.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractSmokeTest {

    @Test
    fun zoneGridInitializesBorderAndTracksVersionOnMutations() {
        val grid = ZoneGrid(width = 10, height = 12)
        assertEquals(0L, grid.version)
        assertEquals(CellType.BORDER, grid.get(0, 0))
        assertEquals(CellType.BORDER, grid.get(9, 11))
        assertEquals(CellType.UNCLAIMED, grid.get(5, 6))
        assertEquals(CellType.BORDER, grid.get(-1, 0))

        assertTrue(grid.set(5, 6, CellType.TRAIL))
        assertEquals(1L, grid.version)
        assertEquals(CellType.TRAIL, grid.get(5, 6))

        // Setting the same cell type again is a no-op and must not bump version.
        assertFalse(grid.set(5, 6, CellType.TRAIL))
        assertEquals(1L, grid.version)

        val snapshot = grid.copy()
        assertEquals(CellType.TRAIL, snapshot.get(5, 6))
        assertEquals(1L, snapshot.version)

        grid.resetToBorderOnly()
        assertEquals(2L, grid.version)
        assertEquals(CellType.UNCLAIMED, grid.get(5, 6))
        assertEquals(CellType.TRAIL, snapshot.get(5, 6))
    }

    @Test
    fun fixedTimestepDriverProducesDeterministicStepsAcrossRefreshRates() {
        val driver60 = FixedTimestepDriver(stepSeconds = 1f / 60f, maxFrameDelta = 0.05f, maxSubStepsPerFrame = 4)
        var steps60 = 0
        repeat(60) {
            driver60.advance(1f / 60f) { steps60++ }
        }

        val driver120 = FixedTimestepDriver(stepSeconds = 1f / 60f, maxFrameDelta = 0.05f, maxSubStepsPerFrame = 4)
        var steps120 = 0
        repeat(120) {
            driver120.advance(1f / 120f) { steps120++ }
        }

        // Allow 1-step float rounding tolerance at 1.0s boundary.
        assertTrue(steps60 in 59..60)
        assertTrue(steps120 in 59..60)
    }

    @Test
    fun fixedTimestepDriverIgnoresNonFiniteAndNonPositiveDeltasWithoutPoisoning() {
        val driver = FixedTimestepDriver(stepSeconds = 1f / 60f, maxFrameDelta = 0.05f, maxSubStepsPerFrame = 4)
        var executed = 0

        assertEquals(0, driver.advance(Float.NaN) { executed++ })
        assertEquals(0, driver.advance(Float.POSITIVE_INFINITY) { executed++ })
        assertEquals(0, driver.advance(Float.NEGATIVE_INFINITY) { executed++ })
        assertEquals(0, driver.advance(-0.5f) { executed++ })
        assertEquals(0, driver.advance(0f) { executed++ })
        assertEquals(0, executed)

        assertEquals(1, driver.advance(1f / 60f) { executed++ })
        assertEquals(1, driver.advance(1f / 60f) { executed++ })
        assertEquals(2, executed)
    }
}
