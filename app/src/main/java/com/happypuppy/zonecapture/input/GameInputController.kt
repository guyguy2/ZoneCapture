package com.happypuppy.zonecapture.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Direction
import com.happypuppy.zonecapture.ui.GameUiPalette
import com.happypuppy.zonecapture.ui.GameUiPrimitives
import com.happypuppy.zonecapture.ui.HitRect
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Dual-mode input controller supporting:
 * 1. Swipe-anywhere steering with dp-scaled threshold and instant drag-origin reset
 *    so rapid continuous swipes (RIGHT -> DOWN -> LEFT) queue turns immediately.
 * 2. Bottom touch-pad mode (ControlMode.DPAD): the entire bottom strip below the
 *    playfield is touch-sensitive for directional swipes (UP/DOWN/LEFT/RIGHT),
 *    while the centered D-pad graphic responds visually to swipes anywhere in the pad.
 */
class GameInputController(
    private val onDirection: (Direction) -> Unit,
    private val densityProvider: () -> Float = { Gdx.graphics.density },
) {
    var controlMode: ControlMode = ControlMode.SWIPE
        set(value) {
            if (field != value) {
                field = value
                reset()
            }
        }

    var inputEnabled: Boolean = false

    private var activePointer: Int = -1
    private var anchorX: Float = 0f
    private var anchorY: Float = 0f

    private var knobOffsetX: Float = 0f
    private var knobOffsetY: Float = 0f
    private var activeDpadDirection: Direction = Direction.NONE

    private var worldWidth: Float = 540f
    private var worldHeight: Float = 960f
    private var safeBottomInset: Float = 0f
    private var bottomZoneTopY: Float = DEFAULT_BOTTOM_ZONE_HEIGHT

    fun setLayout(
        worldW: Float,
        worldH: Float,
        safeBottom: Float,
        bottomZoneTopY: Float = safeBottom + DEFAULT_BOTTOM_ZONE_HEIGHT,
    ) {
        worldWidth = worldW.coerceAtLeast(1f)
        worldHeight = worldH.coerceAtLeast(1f)
        safeBottomInset = safeBottom.coerceAtLeast(0f)
        val minTop = safeBottomInset + DPAD_RADIUS * 2f + 16f
        val maxTop = (worldHeight * 0.45f).coerceAtLeast(minTop)
        this.bottomZoneTopY = bottomZoneTopY.coerceIn(minTop, maxTop)
    }

    fun reset() {
        activePointer = -1
        anchorX = 0f
        anchorY = 0f
        knobOffsetX = 0f
        knobOffsetY = 0f
        activeDpadDirection = Direction.NONE
    }

    fun swipeThresholdWorld(): Float {
        val density = densityProvider().let { if (it.isFinite()) it else 2f }.coerceIn(0.75f, 4.5f)
        val screenW = Gdx.graphics?.width ?: 0
        return if (screenW > 0) {
            val pxToWorld = worldWidth / screenW.toFloat()
            (density * SWIPE_THRESHOLD_DP * pxToWorld).coerceIn(MIN_WORLD_SWIPE_THRESHOLD, MAX_WORLD_SWIPE_THRESHOLD)
        } else {
            // Pure-JVM unit test fallback when Gdx.graphics is null.
            (density * SWIPE_THRESHOLD_DP).coerceIn(MIN_WORLD_SWIPE_THRESHOLD, 48f)
        }
    }

    fun bottomPadBounds(): HitRect {
        val padY = safeBottomInset + BOTTOM_PAD_MARGIN_BOTTOM
        val padH = (bottomZoneTopY - padY - BOTTOM_PAD_MARGIN_TOP).coerceAtLeast(DPAD_RADIUS * 2f)
        val padW = (worldWidth - BOTTOM_PAD_SIDE_MARGIN * 2f).coerceAtLeast(DPAD_RADIUS * 2f)
        return HitRect(BOTTOM_PAD_SIDE_MARGIN, padY, padW, padH)
    }

    fun bottomZoneTop(): Float = bottomZoneTopY

    fun dpadCenter(): Pair<Float, Float> {
        val pad = bottomPadBounds()
        val cx = worldWidth * 0.5f
        val cy = (pad.y + pad.h * 0.5f).coerceAtMost(worldHeight * 0.45f)
        return cx to cy
    }

    fun dpadRadius(): Float = DPAD_RADIUS

    fun activeDirection(): Direction = activeDpadDirection

    fun knobOffset(): Pair<Float, Float> = knobOffsetX to knobOffsetY

    fun onTouchDown(pointer: Int, worldX: Float, worldY: Float): Boolean {
        if (!inputEnabled) return false
        if (activePointer != -1) return false

        return when (controlMode) {
            ControlMode.SWIPE -> {
                activePointer = pointer
                anchorX = worldX
                anchorY = worldY
                true
            }
            ControlMode.DPAD -> {
                if (worldY <= bottomZoneTopY) {
                    activePointer = pointer
                    anchorX = worldX
                    anchorY = worldY
                    knobOffsetX = 0f
                    knobOffsetY = 0f
                    activeDpadDirection = Direction.NONE
                    true
                } else {
                    false
                }
            }
        }
    }

    fun onTouchDragged(pointer: Int, worldX: Float, worldY: Float): Boolean {
        if (!inputEnabled || pointer != activePointer) return false

        return when (controlMode) {
            ControlMode.SWIPE -> handleSwipeDrag(worldX, worldY)
            ControlMode.DPAD -> handleBottomPadSwipe(worldX, worldY)
        }
    }

    fun onTouchUp(pointer: Int): Boolean {
        if (pointer != activePointer) return false
        activePointer = -1
        knobOffsetX = 0f
        knobOffsetY = 0f
        activeDpadDirection = Direction.NONE
        return true
    }

    fun drawOverlay(shapes: ShapeRenderer) {
        if (controlMode != ControlMode.DPAD) return

        val pad = bottomPadBounds()
        val (cx, cy) = dpadCenter()
        val isActive = activePointer != -1
        val primary = GameUiPalette.ACCENT_PRIMARY
        val hud = GameUiPalette.SURFACE_HUD
        val elevated = GameUiPalette.SURFACE_ELEVATED
        val subtle = GameUiPalette.BORDER_SUBTLE

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Full-width bottom touch-pad surface showing the entire bottom area is active.
        // Use opaque surface fills so rounded-corner circles never double-blend.
        val padBorderColor = if (isActive) primary else subtle
        val padFillColor = if (isActive) PAD_FILL_ACTIVE else PAD_FILL_IDLE
        GameUiPrimitives.drawRoundedRectFilled(
            shapes = shapes,
            x = pad.x,
            y = pad.y,
            w = pad.w,
            h = pad.h,
            radius = 20f,
            color = padBorderColor,
        )
        GameUiPrimitives.drawRoundedRectFilled(
            shapes = shapes,
            x = pad.x + 1.5f,
            y = pad.y + 1.5f,
            w = (pad.w - 3f).coerceAtLeast(1f),
            h = (pad.h - 3f).coerceAtLeast(1f),
            radius = 18.5f,
            color = padFillColor,
        )

        // Outer centered D-pad disc
        shapes.setColor(hud.r, hud.g, hud.b, 0.82f)
        shapes.circle(cx, cy, DPAD_RADIUS, 36)

        // Inner cross arms
        shapes.setColor(elevated.r, elevated.g, elevated.b, 0.90f)
        shapes.rect(cx - 10f, cy - DPAD_RADIUS * 0.72f, 20f, DPAD_RADIUS * 1.44f)
        shapes.rect(cx - DPAD_RADIUS * 0.72f, cy - 10f, DPAD_RADIUS * 1.44f, 20f)

        // Cardinal direction triangles (Y-up world coordinates)
        drawCardinalChevron(shapes, cx, cy + DPAD_RADIUS * 0.64f, Direction.UP, activeDpadDirection == Direction.UP, primary, subtle)
        drawCardinalChevron(shapes, cx, cy - DPAD_RADIUS * 0.64f, Direction.DOWN, activeDpadDirection == Direction.DOWN, primary, subtle)
        drawCardinalChevron(shapes, cx - DPAD_RADIUS * 0.64f, cy, Direction.LEFT, activeDpadDirection == Direction.LEFT, primary, subtle)
        drawCardinalChevron(shapes, cx + DPAD_RADIUS * 0.64f, cy, Direction.RIGHT, activeDpadDirection == Direction.RIGHT, primary, subtle)

        // Centered responsive thumb knob
        shapes.setColor(primary.r, primary.g, primary.b, if (isActive) 0.90f else 0.52f)
        shapes.circle(cx + knobOffsetX, cy + knobOffsetY, KNOB_RADIUS, 28)

        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.setColor(primary.r, primary.g, primary.b, if (isActive) 0.90f else 0.55f)
        shapes.circle(cx, cy, DPAD_RADIUS, 36)
        shapes.setColor(subtle.r, subtle.g, subtle.b, 0.55f)
        shapes.circle(cx, cy, DPAD_RADIUS * DPAD_DEADZONE, 24)
        shapes.end()
    }

    private fun handleSwipeDrag(worldX: Float, worldY: Float): Boolean {
        val threshold = swipeThresholdWorld()
        val dx = worldX - anchorX
        val dy = worldY - anchorY
        if (abs(dx) < threshold && abs(dy) < threshold) return false

        val dir = cardinalFromDelta(dx, dy)
        onDirection(dir)
        // Instant drag-origin reset so rapid multi-turn swipes register without lifting finger.
        anchorX = worldX
        anchorY = worldY
        return true
    }

    private fun handleBottomPadSwipe(worldX: Float, worldY: Float): Boolean {
        val threshold = swipeThresholdWorld()
        val dx = worldX - anchorX
        val dy = worldY - anchorY

        if (abs(dx) >= threshold || abs(dy) >= threshold) {
            val dir = cardinalFromDelta(dx, dy)
            activeDpadDirection = dir
            onDirection(dir)
            anchorX = worldX
            anchorY = worldY
            applyKnobForDirection(dir, liveDx = 0f, liveDy = 0f, threshold = threshold)
            return true
        }

        if (activeDpadDirection == Direction.NONE) {
            val scale = (DPAD_RADIUS * 0.55f) / threshold.coerceAtLeast(1f)
            setClampedKnob(dx * scale, dy * scale, DPAD_RADIUS * 0.55f)
        } else {
            applyKnobForDirection(activeDpadDirection, liveDx = dx, liveDy = dy, threshold = threshold)
        }
        return true
    }

    private fun cardinalFromDelta(dx: Float, dy: Float): Direction =
        if (abs(dx) >= abs(dy)) {
            if (dx > 0f) Direction.RIGHT else Direction.LEFT
        } else {
            // World Y-up: positive dy maps to grid UP (gy - 1), negative dy maps to DOWN (gy + 1).
            if (dy > 0f) Direction.UP else Direction.DOWN
        }

    private fun applyKnobForDirection(
        dir: Direction,
        liveDx: Float,
        liveDy: Float,
        threshold: Float,
    ) {
        val baseMag = DPAD_RADIUS * 0.68f
        val (baseX, baseY) = when (dir) {
            Direction.UP -> 0f to baseMag
            Direction.DOWN -> 0f to -baseMag
            Direction.LEFT -> -baseMag to 0f
            Direction.RIGHT -> baseMag to 0f
            Direction.NONE -> 0f to 0f
        }
        val nudgeScale = (DPAD_RADIUS * 0.25f) / threshold.coerceAtLeast(1f)
        setClampedKnob(baseX + liveDx * nudgeScale, baseY + liveDy * nudgeScale, DPAD_RADIUS)
    }

    private fun setClampedKnob(x: Float, y: Float, maxRadius: Float) {
        val len = hypot(x, y)
        if (len > maxRadius && len > 0f) {
            val scale = maxRadius / len
            knobOffsetX = x * scale
            knobOffsetY = y * scale
        } else {
            knobOffsetX = x
            knobOffsetY = y
        }
    }

    private fun drawCardinalChevron(
        shapes: ShapeRenderer,
        tipCenterX: Float,
        tipCenterY: Float,
        dir: Direction,
        active: Boolean,
        primary: com.badlogic.gdx.graphics.Color,
        subtle: com.badlogic.gdx.graphics.Color,
    ) {
        val c = if (active) primary else subtle
        shapes.setColor(c.r, c.g, c.b, if (active) 0.95f else 0.70f)
        val s = 9f
        when (dir) {
            Direction.UP -> shapes.triangle(
                tipCenterX, tipCenterY + s,
                tipCenterX - s, tipCenterY - s * 0.6f,
                tipCenterX + s, tipCenterY - s * 0.6f,
            )
            Direction.DOWN -> shapes.triangle(
                tipCenterX, tipCenterY - s,
                tipCenterX - s, tipCenterY + s * 0.6f,
                tipCenterX + s, tipCenterY + s * 0.6f,
            )
            Direction.LEFT -> shapes.triangle(
                tipCenterX - s, tipCenterY,
                tipCenterX + s * 0.6f, tipCenterY + s,
                tipCenterX + s * 0.6f, tipCenterY - s,
            )
            Direction.RIGHT -> shapes.triangle(
                tipCenterX + s, tipCenterY,
                tipCenterX - s * 0.6f, tipCenterY + s,
                tipCenterX - s * 0.6f, tipCenterY - s,
            )
            Direction.NONE -> Unit
        }
    }

    companion object {
        const val SWIPE_THRESHOLD_DP = 14f
        const val MIN_WORLD_SWIPE_THRESHOLD = 14f
        const val MAX_WORLD_SWIPE_THRESHOLD = 36f

        const val DPAD_RADIUS = 66f
        const val KNOB_RADIUS = 26f
        const val DPAD_DEADZONE = 0.22f
        const val DEFAULT_BOTTOM_ZONE_HEIGHT = 180f
        const val BOTTOM_PAD_SIDE_MARGIN = 12f
        const val BOTTOM_PAD_MARGIN_BOTTOM = 8f
        const val BOTTOM_PAD_MARGIN_TOP = 10f

        private val PAD_FILL_IDLE = com.badlogic.gdx.graphics.Color(0.055f, 0.082f, 0.153f, 1f)
        private val PAD_FILL_ACTIVE = com.badlogic.gdx.graphics.Color(0.082f, 0.122f, 0.220f, 1f)
    }
}
