package com.happypuppy.zonecapture.render

import com.happypuppy.zonecapture.ZoneCaptureGdxGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMarkerMathTest {

    @Test
    fun edgeProximityAndCornerDetectionCoverAllEdgesCornersAndInterior() {
        val w = 40
        val h = 60

        val corners = listOf(
            0 to 0,
            w - 1 to 0,
            0 to h - 1,
            w - 1 to h - 1,
        )
        for ((x, y) in corners) {
            assertEquals("Corner ($x,$y) proximity", 1.0f, PlayerMarkerMath.edgeProximity(x, y, w, h), 0.0001f)
            assertTrue("Corner ($x,$y) isAtCorner", PlayerMarkerMath.isAtCorner(x, y, w, h))
        }

        val edges = listOf(
            20 to 0,
            20 to h - 1,
            0 to 30,
            w - 1 to 30,
        )
        for ((x, y) in edges) {
            assertEquals("Edge ($x,$y) proximity", 1.0f, PlayerMarkerMath.edgeProximity(x, y, w, h), 0.0001f)
            assertFalse("Edge ($x,$y) not corner", PlayerMarkerMath.isAtCorner(x, y, w, h))
        }

        assertEquals(0.65f, PlayerMarkerMath.edgeProximity(1, 20, w, h), 0.0001f)
        assertEquals(0.65f, PlayerMarkerMath.edgeProximity(20, h - 2, w, h), 0.0001f)
        assertEquals(0.35f, PlayerMarkerMath.edgeProximity(2, 20, w, h), 0.0001f)
        assertEquals(0.35f, PlayerMarkerMath.edgeProximity(w - 3, 20, w, h), 0.0001f)
        assertEquals(0.0f, PlayerMarkerMath.edgeProximity(3, 20, w, h), 0.0001f)
        assertEquals(0.0f, PlayerMarkerMath.edgeProximity(20, 30, w, h), 0.0001f)
        assertFalse(PlayerMarkerMath.isAtCorner(20, 30, w, h))
    }

    @Test
    fun fillMetricsMaintainsConcentricLayeringAndBoostsAtEdges() {
        val cellSize = 12f
        val interior = PlayerMarkerMetrics()
        val edge = PlayerMarkerMetrics()
        val corner = PlayerMarkerMetrics()

        PlayerMarkerMath.fillMetrics(
            out = interior,
            cellSize = cellSize,
            gridX = 20,
            gridY = 30,
            gridWidth = 40,
            gridHeight = 60,
            dangerProximity = 0f,
            elapsedTime = 0f,
            reducedMotion = true,
        )
        PlayerMarkerMath.fillMetrics(
            out = edge,
            cellSize = cellSize,
            gridX = 20,
            gridY = 0,
            gridWidth = 40,
            gridHeight = 60,
            dangerProximity = 0f,
            elapsedTime = 0f,
            reducedMotion = true,
        )
        PlayerMarkerMath.fillMetrics(
            out = corner,
            cellSize = cellSize,
            gridX = 0,
            gridY = 0,
            gridWidth = 40,
            gridHeight = 60,
            dangerProximity = 0f,
            elapsedTime = 0f,
            reducedMotion = true,
        )

        for ((label, m) in listOf("interior" to interior, "edge" to edge, "corner" to corner)) {
            assertTrue("$label backing < ring", m.innerBackingRadius < m.contrastRingRadius)
            assertTrue("$label ring < outerRim", m.contrastRingRadius < m.outerRimRadius)
            assertTrue("$label outerRim < outerGlow", m.outerRimRadius < m.outerGlowRadius)
            assertTrue("$label tickInner < tickOuter", m.reticleTickInnerRadius < m.reticleTickOuterRadius)
        }

        assertFalse(interior.isOnOuterEdge)
        assertTrue(edge.isOnOuterEdge)
        assertFalse(edge.isAtCorner)
        assertTrue(corner.isOnOuterEdge)
        assertTrue(corner.isAtCorner)

        assertTrue(edge.outerGlowRadius > interior.outerGlowRadius)
        assertTrue(edge.outerGlowAlpha > interior.outerGlowAlpha)
        assertTrue(edge.reticleTickOuterRadius > interior.reticleTickOuterRadius)
        assertTrue(edge.reticleTickAlpha > interior.reticleTickAlpha)
        assertEquals(edge.outerGlowRadius, corner.outerGlowRadius, 0.0001f)
    }

    @Test
    fun reducedMotionHoldsOuterGlowRadiusConstantAcrossTimeWithFullEdgeAlpha() {
        val m1 = PlayerMarkerMetrics()
        val m2 = PlayerMarkerMetrics()

        PlayerMarkerMath.fillMetrics(
            out = m1,
            cellSize = 12f,
            gridX = 0,
            gridY = 30,
            gridWidth = 40,
            gridHeight = 60,
            dangerProximity = 0f,
            elapsedTime = 0.0f,
            reducedMotion = true,
        )
        PlayerMarkerMath.fillMetrics(
            out = m2,
            cellSize = 12f,
            gridX = 0,
            gridY = 30,
            gridWidth = 40,
            gridHeight = 60,
            dangerProximity = 0f,
            elapsedTime = 0.25f,
            reducedMotion = true,
        )

        assertEquals(m1.outerGlowRadius, m2.outerGlowRadius, 0.0001f)
        assertEquals(1.0f, m1.reticleTickAlpha, 0.0001f)
        assertTrue(m1.outerGlowAlpha >= 0.48f)
    }

    @Test
    fun playerMarkerClearsViewportEdgesHudAndSafeReserveAcrossAllCornersAndEdges() {
        data class ViewportConfig(val name: String, val worldW: Float, val worldH: Float, val safeTop: Float, val safeBottom: Float)

        val configs = listOf(
            ViewportConfig("standard_16_9", 540f, 960f, 0f, 0f),
            ViewportConfig("pixel_10_20_9", 540f, 1200f, 48f, 32f),
            ViewportConfig("compact_portrait", 540f, 840f, 36f, 24f),
        )
        val reserves = listOf(
            "SWIPE" to ZoneCaptureGdxGame.SWIPE_RESERVE_WORLD,
            "DPAD" to ZoneCaptureGdxGame.DPAD_RESERVE_WORLD,
        )
        val edgePositions = listOf(
            0 to 0,
            20 to 0,
            39 to 0,
            0 to 30,
            39 to 30,
            0 to 59,
            20 to 59,
            39 to 59,
        )

        val metrics = PlayerMarkerMetrics()
        for (cfg in configs) {
            for ((modeName, reserve) in reserves) {
                val layout = BoardLayoutCalculator.compute(
                    worldW = cfg.worldW,
                    worldH = cfg.worldH,
                    safeTop = cfg.safeTop,
                    safeBottom = cfg.safeBottom,
                    dpadReserve = reserve,
                )
                val hudBottomY = cfg.worldH - cfg.safeTop - BoardLayoutCalculator.TOP_HUD_HEIGHT
                val bottomFloorY = cfg.safeBottom + reserve

                for ((gx, gy) in edgePositions) {
                    // Use peak pulse time (sin(elapsedTime * 7.5f) == 1f) to verify worst-case radius.
                    PlayerMarkerMath.fillMetrics(
                        out = metrics,
                        cellSize = layout.cellSize,
                        gridX = gx,
                        gridY = gy,
                        gridWidth = layout.gridWidth,
                        gridHeight = layout.gridHeight,
                        dangerProximity = 1f,
                        elapsedTime = (Math.PI / (2.0 * 7.5)).toFloat(),
                        reducedMotion = false,
                    )
                    val cx = layout.cellCenterX(gx)
                    val cy = layout.cellCenterY(gy)
                    val r = metrics.maxVisualRadius
                    val tag = "${cfg.name}/$modeName@($gx,$gy)"

                    assertTrue("$tag left ${cx - r} >= 0", cx - r >= 0f)
                    assertTrue("$tag right ${cx + r} <= ${cfg.worldW}", cx + r <= cfg.worldW)
                    assertTrue("$tag top ${cy + r} <= hudBottom $hudBottomY", cy + r <= hudBottomY)
                    assertTrue("$tag bottom ${cy - r} >= floor $bottomFloorY", cy - r >= bottomFloorY)
                }
            }
        }
    }
}
