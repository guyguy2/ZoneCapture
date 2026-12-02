package com.happypuppy.zonecapture.render

import com.happypuppy.zonecapture.core.Direction
import org.junit.Assert.assertEquals
import org.junit.Test

class SectorThemeAndAnimTest {

    @Test
    fun sectorThemeLoopsAcrossLevelsAndClampsNonPositiveInputs() {
        assertEquals(SectorTheme.CYBER_GRID, SectorTheme.forLevel(-5))
        assertEquals(SectorTheme.CYBER_GRID, SectorTheme.forLevel(0))
        assertEquals(SectorTheme.CYBER_GRID, SectorTheme.forLevel(1))
        assertEquals(SectorTheme.EMERALD_NEXUS, SectorTheme.forLevel(2))
        assertEquals(SectorTheme.SOLAR_FORGE, SectorTheme.forLevel(3))
        assertEquals(SectorTheme.NEBULA_CORE, SectorTheme.forLevel(4))
        assertEquals(SectorTheme.CYBER_GRID, SectorTheme.forLevel(5))
        assertEquals(SectorTheme.EMERALD_NEXUS, SectorTheme.forLevel(6))
    }

    @Test
    fun loopFrameCyclesCleanlyWithPhaseOffset() {
        assertEquals(0, SpriteAnimMath.loopFrame(0.0f, 10f, 2))
        assertEquals(1, SpriteAnimMath.loopFrame(0.11f, 10f, 2))
        assertEquals(0, SpriteAnimMath.loopFrame(0.21f, 10f, 2))
        assertEquals(1, SpriteAnimMath.loopFrame(0.0f, 10f, 2, phaseOffset = 1))
        assertEquals(0, SpriteAnimMath.loopFrame(0.0f, 10f, 1))
    }

    @Test
    fun pingPongFrameOscillatesAcrossThreeFrames() {
        // 3 frames -> period 4: 0, 1, 2, 1, 0, 1, 2, 1
        assertEquals(0, SpriteAnimMath.pingPongFrame(0.00f, 10f, 3))
        assertEquals(1, SpriteAnimMath.pingPongFrame(0.11f, 10f, 3))
        assertEquals(2, SpriteAnimMath.pingPongFrame(0.21f, 10f, 3))
        assertEquals(1, SpriteAnimMath.pingPongFrame(0.31f, 10f, 3))
        assertEquals(0, SpriteAnimMath.pingPongFrame(0.41f, 10f, 3))
        assertEquals(2, SpriteAnimMath.pingPongFrame(0.00f, 10f, 3, phaseOffset = 2))
    }

    @Test
    fun headingDegreesMapDirectionsForUpFacingShipSprite() {
        assertEquals(0f, SpriteAnimMath.headingDegreesFor(Direction.UP), 0.001f)
        assertEquals(0f, SpriteAnimMath.headingDegreesFor(Direction.NONE), 0.001f)
        assertEquals(-90f, SpriteAnimMath.headingDegreesFor(Direction.RIGHT), 0.001f)
        assertEquals(180f, SpriteAnimMath.headingDegreesFor(Direction.DOWN), 0.001f)
        assertEquals(90f, SpriteAnimMath.headingDegreesFor(Direction.LEFT), 0.001f)
    }

    @Test
    fun stepAngleDegreesTakesShortestArcAcross180Boundary() {
        // From +170 to -90 (270): shortest arc is +100 deg through 180 -> -90
        val step1 = SpriteAnimMath.stepAngleDegrees(170f, -90f, 30f)
        assertEquals(-160f, step1, 0.001f)

        // From -170 to +90: shortest arc is -100 deg through -180 -> +90
        val step2 = SpriteAnimMath.stepAngleDegrees(-170f, 90f, 30f)
        assertEquals(160f, step2, 0.001f)

        // Snaps exactly when within maxDeltaDeg
        val snapped = SpriteAnimMath.stepAngleDegrees(82f, 90f, 15f)
        assertEquals(90f, snapped, 0.001f)
    }
}
