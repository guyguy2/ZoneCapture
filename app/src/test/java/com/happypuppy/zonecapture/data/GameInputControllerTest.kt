package com.happypuppy.zonecapture.data

import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Direction
import com.happypuppy.zonecapture.input.GameInputController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameInputControllerTest {

    @Test
    fun swipeEmitsDirectionWithoutFingerLiftAndResetsOriginForRapidMultiTurn() {
        val emitted = mutableListOf<Direction>()
        val controller = GameInputController(
            onDirection = { emitted += it },
            densityProvider = { 1f },
        ).apply {
            inputEnabled = true
            setLayout(540f, 960f, safeBottom = 0f)
        }

        assertTrue(controller.onTouchDown(pointer = 0, worldX = 200f, worldY = 400f))

        // Drag smaller than threshold (14f at density 1f) emits nothing.
        assertFalse(controller.onTouchDragged(pointer = 0, worldX = 210f, worldY = 405f))
        assertTrue(emitted.isEmpty())

        // Cross RIGHT threshold without lifting finger.
        assertTrue(controller.onTouchDragged(pointer = 0, worldX = 225f, worldY = 405f))
        // Immediately bend DOWN (Y-up: negative dy -> Direction.DOWN) from new origin (225, 405).
        assertTrue(controller.onTouchDragged(pointer = 0, worldX = 225f, worldY = 385f))
        // Immediately bend LEFT from (225, 385).
        assertTrue(controller.onTouchDragged(pointer = 0, worldX = 205f, worldY = 385f))
        // Immediately bend UP (positive dy -> Direction.UP) from (205, 385).
        assertTrue(controller.onTouchDragged(pointer = 0, worldX = 205f, worldY = 405f))

        assertEquals(
            listOf(Direction.RIGHT, Direction.DOWN, Direction.LEFT, Direction.UP),
            emitted,
        )
        assertTrue(controller.onTouchUp(pointer = 0))
    }

    @Test
    fun swipeThresholdScalesWithDensityProvider() {
        val emittedLow = mutableListOf<Direction>()
        val lowDensity = GameInputController(
            onDirection = { emittedLow += it },
            densityProvider = { 1f },
        ).apply { inputEnabled = true }

        val emittedHigh = mutableListOf<Direction>()
        val highDensity = GameInputController(
            onDirection = { emittedHigh += it },
            densityProvider = { 3f },
        ).apply { inputEnabled = true }

        assertTrue(highDensity.swipeThresholdWorld() > lowDensity.swipeThresholdWorld())

        lowDensity.onTouchDown(0, 100f, 100f)
        highDensity.onTouchDown(0, 100f, 100f)

        // 20-unit swipe triggers at density=1 (threshold 14) but not at density=3 (threshold 42).
        assertTrue(lowDensity.onTouchDragged(0, 120f, 100f))
        assertFalse(highDensity.onTouchDragged(0, 120f, 100f))
        assertEquals(listOf(Direction.RIGHT), emittedLow)
        assertTrue(emittedHigh.isEmpty())

        // 45-unit swipe triggers at density=3.
        assertTrue(highDensity.onTouchDragged(0, 145f, 100f))
        assertEquals(listOf(Direction.RIGHT), emittedHigh)
    }

    @Test
    fun inputEnabledGatesTouchesAndResetClearsActivePointer() {
        val emitted = mutableListOf<Direction>()
        val controller = GameInputController(
            onDirection = { emitted += it },
            densityProvider = { 1f },
        )

        // Disabled by default -> ignores touchDown and drag.
        assertFalse(controller.onTouchDown(0, 100f, 100f))
        assertFalse(controller.onTouchDragged(0, 160f, 100f))
        assertTrue(emitted.isEmpty())

        controller.inputEnabled = true
        assertTrue(controller.onTouchDown(0, 100f, 100f))
        // Simulate pause -> reset() drops active pointer.
        controller.reset()
        assertFalse(controller.onTouchDragged(0, 160f, 100f))
        assertFalse(controller.onTouchUp(0))
        assertTrue(emitted.isEmpty())
    }

    @Test
    fun swipeEnforcesMultiTouchPointerIsolation() {
        val emitted = mutableListOf<Direction>()
        val controller = GameInputController(
            onDirection = { emitted += it },
            densityProvider = { 1f },
        ).apply { inputEnabled = true }

        assertTrue(controller.onTouchDown(pointer = 0, worldX = 100f, worldY = 100f))
        // Second finger cannot hijack active pointer.
        assertFalse(controller.onTouchDown(pointer = 1, worldX = 300f, worldY = 300f))
        assertFalse(controller.onTouchDragged(pointer = 1, worldX = 360f, worldY = 300f))
        assertFalse(controller.onTouchUp(pointer = 1))
        assertTrue(emitted.isEmpty())

        // Original pointer still drives steering.
        assertTrue(controller.onTouchDragged(pointer = 0, worldX = 130f, worldY = 100f))
        assertEquals(listOf(Direction.RIGHT), emitted)
    }

    @Test
    fun bottomPadSwipesAnywhereAcrossFullWidthAndDrivesCenteredGraphic() {
        val emitted = mutableListOf<Direction>()
        val controller = GameInputController(
            onDirection = { emitted += it },
            densityProvider = { 1f },
        ).apply {
            controlMode = ControlMode.DPAD
            inputEnabled = true
            setLayout(worldW = 540f, worldH = 960f, safeBottom = 40f, bottomZoneTopY = 220f)
        }

        val (cx, cy) = controller.dpadCenter()
        val r = controller.dpadRadius()
        val pad = controller.bottomPadBounds()
        assertEquals(270f, cx, 0.01f)
        assertTrue("Centered graphic must sit inside bottom pad", cy > pad.y && cy < pad.y + pad.h)
        assertTrue("D-pad diameter must exceed 48dp floor", r * 2f >= 48f)
        assertTrue("Bottom pad spans nearly full screen width", pad.w >= 500f)

        // Touch above the bottom zone (on the playfield) is ignored in DPAD mode.
        assertFalse(controller.onTouchDown(pointer = 0, worldX = cx, worldY = 260f))

        // Start swipe on the far-left edge of the bottom zone (well outside the center circle).
        assertTrue(controller.onTouchDown(pointer = 0, worldX = 24f, worldY = 120f))
        assertEquals(Direction.NONE, controller.activeDirection())
        assertTrue(emitted.isEmpty())

        // Swipe RIGHT -> centered knob deflects right (+x) and activeDirection becomes RIGHT.
        assertTrue(controller.onTouchDragged(0, 50f, 120f))
        assertEquals(Direction.RIGHT, controller.activeDirection())
        assertTrue(controller.knobOffset().first > 20f)

        // Continuous bend UP -> DOWN -> LEFT without lifting finger.
        assertTrue(controller.onTouchDragged(0, 50f, 150f))
        assertEquals(Direction.UP, controller.activeDirection())
        assertTrue(controller.knobOffset().second > 20f)

        assertTrue(controller.onTouchDragged(0, 50f, 120f))
        assertEquals(Direction.DOWN, controller.activeDirection())
        assertTrue(controller.knobOffset().second < -20f)

        assertTrue(controller.onTouchDragged(0, 20f, 120f))
        assertEquals(Direction.LEFT, controller.activeDirection())
        assertTrue(controller.knobOffset().first < -20f)

        assertEquals(
            listOf(Direction.RIGHT, Direction.UP, Direction.DOWN, Direction.LEFT),
            emitted,
        )

        // Releasing finger snaps centered graphic back to neutral.
        assertTrue(controller.onTouchUp(0))
        assertEquals(Direction.NONE, controller.activeDirection())
        assertEquals(0f, controller.knobOffset().first, 0.01f)
        assertEquals(0f, controller.knobOffset().second, 0.01f)

        // Start swipe on the far-right edge of the bottom zone.
        emitted.clear()
        assertTrue(controller.onTouchDown(pointer = 1, worldX = 516f, worldY = 95f))
        assertTrue(controller.onTouchDragged(1, 516f, 125f))
        assertEquals(listOf(Direction.UP), emitted)
        assertEquals(Direction.UP, controller.activeDirection())
        assertTrue(controller.knobOffset().second > 20f)
        assertTrue(controller.onTouchUp(1))
    }
}
