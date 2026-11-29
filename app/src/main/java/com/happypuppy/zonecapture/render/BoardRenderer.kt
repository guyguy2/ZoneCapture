package com.happypuppy.zonecapture.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.PixmapTextureData
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.Disposable
import com.happypuppy.zonecapture.core.CellType
import com.happypuppy.zonecapture.core.Direction
import com.happypuppy.zonecapture.core.EnemyState
import com.happypuppy.zonecapture.core.EnemyType
import com.happypuppy.zonecapture.core.GamePhase
import com.happypuppy.zonecapture.core.SimEvent
import com.happypuppy.zonecapture.core.ZoneGrid
import com.happypuppy.zonecapture.core.ZoneSimulation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * GPU-cached dark-neon playfield and VFX renderer.
 * Rebuilds the offscreen board Pixmap -> Texture only when [ZoneGrid.version] changes (P1-2),
 * and renders pulsing trails, orb motion tails, rotating spiky tracers, claim-waves,
 * burst particles, floating combo text, danger warning pulses, and damped camera shake.
 */
class BoardRenderer : Disposable {
    private var boardPixmap: Pixmap? = null
    private var boardTexture: Texture? = null
    private var cachedGridVersion: Long = -1L
    private var cachedW: Int = -1
    private var cachedH: Int = -1

    private var elapsedTime: Float = 0f
    private var tracerAngle: Float = 0f
    private var trauma: Float = 0f
    private var hitStopTimer: Float = 0f
    private var dangerBoost: Float = 0f
    private var impactFlashAlpha: Float = 0f
    private val impactFlashColor = Color(1f, 0.44f, 0.52f, 0f)

    private val scratchColor = Color()
    private val scratchColor2 = Color()
    private val glyphLayout = GlyphLayout()

    private val claimWaves = Array(MAX_CLAIM_WAVES) { ClaimWave() }
    private var nextWaveSlot = 0

    private val shockwaves = Array(MAX_SHOCKWAVES) { Shockwave() }
    private var nextShockwaveSlot = 0

    private val particles = Array(MAX_PARTICLES) { Particle() }
    private var nextParticleSlot = 0

    private val floatingTexts = Array(MAX_FLOATING_TEXTS) { FloatingText() }
    private var nextTextSlot = 0

    private val orbHistories = HashMap<Int, OrbHistory>(16)
    private val activeOrbIds = HashSet<Int>(16)
    private val staleOrbIds = ArrayList<Int>(16)

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        layout: BoardLayout,
        sim: ZoneSimulation,
        events: List<SimEvent>,
        dt: Float,
        reducedMotion: Boolean,
    ): Pair<Float, Float> {
        val clampedDt = dt.coerceIn(0f, 0.05f)
        elapsedTime += clampedDt

        ingestEvents(events, layout, sim.grid, reducedMotion)

        val effectDt: Float
        if (hitStopTimer > 0f && !reducedMotion) {
            hitStopTimer = (hitStopTimer - clampedDt).coerceAtLeast(0f)
            effectDt = clampedDt * 0.15f
        } else {
            hitStopTimer = 0f
            effectDt = clampedDt
        }

        if (!reducedMotion) {
            tracerAngle += effectDt * 4.2f
            if (tracerAngle > TWO_PI) tracerAngle -= TWO_PI
        }
        dangerBoost = (dangerBoost - clampedDt * 2.2f).coerceAtLeast(0f)
        impactFlashAlpha = (impactFlashAlpha - clampedDt * 2.4f).coerceAtLeast(0f)

        stepEffects(effectDt)

        val shakeOffset = stepShake(clampedDt, reducedMotion)
        val ox = layout.originX + shakeOffset.first
        val oy = layout.originY + shakeOffset.second

        if (sim.phase == GamePhase.PLAYING) {
            updateOrbHistories(sim.enemies, effectDt)
        } else if (sim.phase == GamePhase.READY) {
            orbHistories.clear()
        }

        // 1. Cached offscreen grid texture (1 quad draw call).
        ensureBoardTexture(sim.grid)
        val texture = boardTexture
        if (texture != null) {
            batch.begin()
            batch.color = Color.WHITE
            batch.draw(texture, ox, oy, layout.boardWidth, layout.boardHeight)
            batch.end()
        }

        // Re-enable GL_BLEND after SpriteBatch.end() before translucent ShapeRenderer draws.
        enableAlphaBlend()

        // 2. Subtle structural inner grid lines and outer neon frame.
        drawGridLines(shapes, layout, ox, oy)

        // 3. Translucent filled effects, trail ribbon, entities, particles, danger & flash overlays.
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawClaimWaves(shapes, layout, ox, oy, reducedMotion)
        drawActiveTrail(shapes, layout, sim, ox, oy, reducedMotion)
        drawShockwaves(shapes, layout, ox, oy)
        drawEnemies(shapes, layout, sim.enemies, ox, oy, reducedMotion)
        drawPlayerCursor(shapes, layout, sim, ox, oy, reducedMotion)
        drawParticles(shapes, ox, oy)
        drawDangerVignette(shapes, layout, sim, ox, oy, reducedMotion)
        drawImpactFlash(shapes, layout, ox, oy)
        shapes.end()

        // 4. Crisp neon border outline around the playfield.
        drawBoardOutline(shapes, layout, sim, ox, oy, reducedMotion)

        // 5. Floating combo / score popup text.
        drawFloatingTexts(batch, font, ox, oy)

        // Ensure GL_BLEND stays enabled for downstream ShapeRenderer callers (e.g., D-Pad overlay).
        enableAlphaBlend()

        return shakeOffset
    }

    fun resetEffects() {
        cachedGridVersion = -1L
        trauma = 0f
        hitStopTimer = 0f
        dangerBoost = 0f
        impactFlashAlpha = 0f
        for (w in claimWaves) w.active = false
        for (s in shockwaves) s.active = false
        for (p in particles) p.active = false
        for (t in floatingTexts) t.active = false
        orbHistories.clear()
    }

    fun invalidateTexture() {
        boardTexture?.dispose()
        boardTexture = null
        cachedGridVersion = -1L
    }

    override fun dispose() {
        boardTexture?.dispose()
        boardTexture = null
        boardPixmap?.dispose()
        boardPixmap = null
    }

    private fun ingestEvents(
        events: List<SimEvent>,
        layout: BoardLayout,
        grid: ZoneGrid,
        reducedMotion: Boolean,
    ) {
        for (i in events.indices) {
            when (val event = events[i]) {
                is SimEvent.ZoneCaptured -> {
                    spawnClaimWave(event, grid, reducedMotion)
                    val isBig = event.comboMultiplier > 1f || event.capturedCells.size > 20 || event.percentGain >= 8
                    val cx = event.center.x * layout.cellSize
                    val cy = (layout.gridHeight - event.center.y) * layout.cellSize

                    if (isBig) {
                        val ringRadius = (sqrt(event.capturedCells.size.toFloat()) * 1.1f).coerceIn(5f, 18f) * layout.cellSize
                        spawnShockwave(cx, cy, ringRadius, 0.48f, COLOR_ACCENT_CYAN)
                        val count = if (reducedMotion) 8 else 28
                        spawnBurst(cx, cy, count, layout.cellSize * 12f, COLOR_ACCENT_CYAN, COLOR_ACCENT_EMERALD)
                        if (!reducedMotion && (event.percentGain >= 14 || event.comboMultiplier >= 2f)) {
                            addTrauma(0.24f)
                        }
                    } else if (!reducedMotion && event.capturedCells.isNotEmpty()) {
                        spawnBurst(cx, cy, 8, layout.cellSize * 7f, COLOR_ACCENT_CYAN, COLOR_ACCENT_EMERALD)
                    }

                    val label = if (event.comboMultiplier > 1.05f) {
                        val mult = ((event.comboMultiplier * 10f).toInt() / 10f)
                        "+${event.points} x$mult  +${event.percentGain}%"
                    } else {
                        "+${event.points}  +${event.percentGain}%"
                    }
                    val textColor = if (isBig) COLOR_TEXT_GOLD else COLOR_TEXT_CYAN
                    spawnFloatingText(
                        text = label,
                        localX = cx.coerceIn(64f, layout.boardWidth - 64f),
                        localY = cy.coerceIn(28f, layout.boardHeight - 36f),
                        scale = if (isBig) 1.25f else 1.05f,
                        color = textColor,
                    )
                }

                is SimEvent.DangerPulse -> {
                    if (event.intensity > dangerBoost) {
                        dangerBoost = event.intensity.coerceIn(0f, 1f)
                    }
                }

                is SimEvent.LifeLost -> {
                    val ix = event.impactPoint.x * layout.cellSize
                    val iy = (layout.gridHeight - event.impactPoint.y) * layout.cellSize
                    spawnShockwave(ix, iy, layout.cellSize * 10f, 0.42f, COLOR_ORB)
                    spawnBurst(
                        ix,
                        iy,
                        if (reducedMotion) 8 else 32,
                        layout.cellSize * 15f,
                        COLOR_ORB,
                        COLOR_TRACER,
                    )
                    if (!reducedMotion) {
                        addTrauma(0.78f)
                        hitStopTimer = 0.065f
                        impactFlashColor.set(COLOR_ORB)
                        impactFlashAlpha = 0.36f
                    } else {
                        impactFlashColor.set(COLOR_ORB)
                        impactFlashAlpha = 0.14f
                    }
                }

                is SimEvent.LevelCleared -> {
                    val cx = layout.boardWidth * 0.5f
                    val cy = layout.boardHeight * 0.5f
                    spawnShockwave(cx, cy, layout.boardWidth * 0.65f, 0.62f, COLOR_ACCENT_EMERALD)
                    spawnBurst(
                        cx,
                        cy,
                        if (reducedMotion) 10 else 42,
                        layout.cellSize * 18f,
                        COLOR_ACCENT_EMERALD,
                        COLOR_ACCENT_CYAN,
                    )
                    if (!reducedMotion) {
                        addTrauma(0.45f)
                        hitStopTimer = 0.055f
                        impactFlashColor.set(COLOR_ACCENT_EMERALD)
                        impactFlashAlpha = 0.30f
                    } else {
                        impactFlashColor.set(COLOR_ACCENT_EMERALD)
                        impactFlashAlpha = 0.12f
                    }
                    spawnFloatingText(
                        text = "CLEAR! +${event.bonusPoints}",
                        localX = cx,
                        localY = cy,
                        scale = 1.4f,
                        color = COLOR_ACCENT_EMERALD,
                    )
                }

                else -> Unit
            }
        }
    }

    private fun ensureBoardTexture(grid: ZoneGrid) {
        if (boardPixmap == null || cachedW != grid.width || cachedH != grid.height) {
            boardTexture?.dispose()
            boardTexture = null
            boardPixmap?.dispose()
            boardPixmap = Pixmap(grid.width, grid.height, Pixmap.Format.RGBA8888)
            cachedW = grid.width
            cachedH = grid.height
            cachedGridVersion = -1L
        }

        val pixmap = boardPixmap ?: return
        var texture = boardTexture
        if (texture == null) {
            texture = Texture(PixmapTextureData(pixmap, null, false, false, true)).apply {
                setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
            }
            boardTexture = texture
            cachedGridVersion = -1L
        }

        if (cachedGridVersion == grid.version) return

        val w = grid.width
        val h = grid.height
        for (y in 0 until h) {
            for (x in 0 until w) {
                val cell = grid.get(x, y)
                val rgba = when (cell) {
                    CellType.UNCLAIMED -> RGBA_UNCLAIMED
                    CellType.BORDER -> RGBA_BORDER
                    CellType.TRAIL -> RGBA_TRAIL_BASE
                    CellType.CLAIMED -> {
                        val isCoastline =
                            isUnclaimedOrTrail(grid, x - 1, y) ||
                                isUnclaimedOrTrail(grid, x + 1, y) ||
                                isUnclaimedOrTrail(grid, x, y - 1) ||
                                isUnclaimedOrTrail(grid, x, y + 1)
                        when {
                            isCoastline -> RGBA_CLAIMED_BEVEL
                            (x % 4 == 0 || y % 4 == 0) -> RGBA_CLAIMED_GRID
                            else -> RGBA_CLAIMED_FILL
                        }
                    }
                }
                pixmap.drawPixel(x, y, rgba)
            }
        }
        texture.load(texture.textureData)
        cachedGridVersion = grid.version
    }

    private fun isUnclaimedOrTrail(grid: ZoneGrid, x: Int, y: Int): Boolean {
        if (!grid.isValid(x, y)) return false
        val t = grid.get(x, y)
        return t == CellType.UNCLAIMED || t == CellType.TRAIL
    }

    private fun drawGridLines(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        ox: Float,
        oy: Float,
    ) {
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = COLOR_GRID_MAJOR
        var gx = 5
        while (gx < layout.gridWidth) {
            val lx = ox + gx * layout.cellSize
            shapes.line(lx, oy, lx, oy + layout.boardHeight)
            gx += 5
        }
        var gy = 5
        while (gy < layout.gridHeight) {
            val ly = oy + (layout.gridHeight - gy) * layout.cellSize
            shapes.line(ox, ly, ox + layout.boardWidth, ly)
            gy += 5
        }
        shapes.end()
    }

    private fun drawClaimWaves(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        val cs = layout.cellSize
        val gh = layout.gridHeight
        for (i in claimWaves.indices) {
            val wave = claimWaves[i]
            if (!wave.active) continue

            val progress = (wave.age / wave.duration).coerceIn(0f, 1f)
            val fade = 1f - progress
            val waveRadius = progress * (wave.maxDist + 4f)

            for (c in 0 until wave.cellCount) {
                val packed = wave.cells[c]
                val gx = packed and 0xFFFF
                val gy = packed ushr 16
                val cx = ox + gx * cs
                val cy = oy + (gh - 1 - gy) * cs

                if (reducedMotion) {
                    scratchColor.set(COLOR_ACCENT_CYAN)
                    scratchColor.a = fade * 0.30f
                    shapes.color = scratchColor
                    shapes.rect(cx, cy, cs, cs)
                } else {
                    val dist = hypot((gx + 0.5f - wave.centerX).toDouble(), (gy + 0.5f - wave.centerY).toDouble()).toFloat()
                    val band = (1f - abs(dist - waveRadius) / 3.2f).coerceIn(0f, 1f)
                    val baseAlpha = fade * 0.22f
                    val crestAlpha = band * fade * 0.65f
                    val totalAlpha = (baseAlpha + crestAlpha).coerceIn(0f, 0.85f)
                    if (totalAlpha > 0.01f) {
                        scratchColor.set(COLOR_ACCENT_CYAN)
                        if (band > 0.45f) {
                            scratchColor.lerp(Color.WHITE, (band - 0.45f) * 1.4f)
                        }
                        scratchColor.a = totalAlpha
                        shapes.color = scratchColor
                        shapes.rect(cx, cy, cs, cs)
                    }
                }
            }
        }
    }

    private fun drawActiveTrail(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        sim: ZoneSimulation,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        val trail = sim.player.trail
        if (trail.isEmpty()) return

        val danger = maxOf(sim.dangerProximity.coerceIn(0f, 1f), dangerBoost)
        val pulse = if (reducedMotion) 0.85f else 0.72f + 0.28f * sin(elapsedTime * 11f)
        val cs = layout.cellSize
        val gh = layout.gridHeight

        scratchColor.set(COLOR_TRAIL_GLOW).lerp(COLOR_ORB, danger * 0.85f)
        scratchColor.a = 0.42f * pulse
        scratchColor2.set(COLOR_TRAIL_CORE).lerp(COLOR_WARN_BRIGHT, danger * 0.7f)
        scratchColor2.a = 0.96f

        val outerWidth = cs * 0.72f
        val innerWidth = cs * 0.30f
        val outerR = outerWidth * 0.5f
        val innerR = innerWidth * 0.5f

        shapes.color = scratchColor
        for (i in trail.indices) {
            val p = trail[i]
            val x1 = ox + (p.x + 0.5f) * cs
            val y1 = oy + (gh - 0.5f - p.y) * cs
            shapes.circle(x1, y1, outerR, 10)
            if (i + 1 < trail.size) {
                val n = trail[i + 1]
                val x2 = ox + (n.x + 0.5f) * cs
                val y2 = oy + (gh - 0.5f - n.y) * cs
                shapes.rectLine(x1, y1, x2, y2, outerWidth)
            }
        }
        val last = trail[trail.size - 1]
        val lx = ox + (last.x + 0.5f) * cs
        val ly = oy + (gh - 0.5f - last.y) * cs
        val px = ox + (sim.player.position.x + 0.5f) * cs
        val py = oy + (gh - 0.5f - sim.player.position.y) * cs
        if (last != sim.player.position) {
            shapes.rectLine(lx, ly, px, py, outerWidth)
        }
        shapes.circle(px, py, outerR, 10)

        shapes.color = scratchColor2
        for (i in trail.indices) {
            val p = trail[i]
            val x1 = ox + (p.x + 0.5f) * cs
            val y1 = oy + (gh - 0.5f - p.y) * cs
            shapes.circle(x1, y1, innerR, 8)
            if (i + 1 < trail.size) {
                val n = trail[i + 1]
                val x2 = ox + (n.x + 0.5f) * cs
                val y2 = oy + (gh - 0.5f - n.y) * cs
                shapes.rectLine(x1, y1, x2, y2, innerWidth)
            }
        }
        if (last != sim.player.position) {
            shapes.rectLine(lx, ly, px, py, innerWidth)
        }
        shapes.circle(px, py, innerR, 8)
    }

    private fun drawEnemies(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        enemies: List<EnemyState>,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        val cs = layout.cellSize
        val gh = layout.gridHeight

        for (i in enemies.indices) {
            val enemy = enemies[i]
            val ex = ox + enemy.position.x * cs
            val ey = oy + (gh - enemy.position.y) * cs
            val er = (enemy.radius * cs).coerceAtLeast(cs * 0.42f)

            if (enemy.type == EnemyType.ORB) {
                drawOrbEnemy(shapes, enemy.id, ex, ey, er, cs, gh, ox, oy, reducedMotion)
            } else {
                drawTracerEnemy(shapes, ex, ey, er, reducedMotion)
            }
        }
    }

    private fun drawOrbEnemy(
        shapes: ShapeRenderer,
        id: Int,
        ex: Float,
        ey: Float,
        er: Float,
        cs: Float,
        gh: Int,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        // Motion tail history.
        val history = orbHistories[id]
        if (history != null && history.count > 1 && !reducedMotion) {
            for (k in 0 until history.count - 1) {
                val t = (k + 1).toFloat() / history.count.toFloat()
                val tx = ox + history.xs[k] * cs
                val ty = oy + (gh - history.ys[k]) * cs
                scratchColor.set(COLOR_ORB)
                scratchColor.a = t * 0.28f
                shapes.color = scratchColor
                shapes.circle(tx, ty, er * (0.30f + 0.48f * t), 10)
            }
        }

        // Soft outer magenta/coral neon glow.
        scratchColor.set(COLOR_ORB)
        scratchColor.a = 0.20f
        shapes.color = scratchColor
        shapes.circle(ex, ey, er * 1.85f, 18)

        scratchColor.a = 0.46f
        shapes.color = scratchColor
        shapes.circle(ex, ey, er * 1.28f, 16)

        // Core body and hot highlight.
        shapes.color = COLOR_ORB
        shapes.circle(ex, ey, er, 16)

        shapes.color = COLOR_ORB_CORE
        shapes.circle(ex, ey, er * 0.44f, 12)
    }

    private fun drawTracerEnemy(
        shapes: ShapeRenderer,
        ex: Float,
        ey: Float,
        er: Float,
        reducedMotion: Boolean,
    ) {
        // Outer amber aura.
        scratchColor.set(COLOR_TRACER)
        scratchColor.a = 0.24f
        shapes.color = scratchColor
        shapes.circle(ex, ey, er * 1.75f, 16)

        val baseAngle = if (reducedMotion) 0f else tracerAngle
        val outerR = er * 1.38f
        val innerR = er * 0.56f

        // 6 rotating amber spikes.
        shapes.color = COLOR_TRACER
        for (k in 0 until 6) {
            val a = baseAngle + k * (TWO_PI / 6f)
            val tipX = ex + cos(a) * outerR
            val tipY = ey + sin(a) * outerR
            val leftX = ex + cos(a - 0.36f) * innerR
            val leftY = ey + sin(a - 0.36f) * innerR
            val rightX = ex + cos(a + 0.36f) * innerR
            val rightY = ey + sin(a + 0.36f) * innerR
            shapes.triangle(tipX, tipY, leftX, leftY, rightX, rightY)
        }

        // Inner counter-rotating diamond core.
        val coreAngle = -baseAngle * 0.7f
        val coreR = er * 0.72f
        val ax = ex + cos(coreAngle) * coreR
        val ay = ey + sin(coreAngle) * coreR
        val bx = ex + cos(coreAngle + HALF_PI) * coreR
        val by = ey + sin(coreAngle + HALF_PI) * coreR
        val cx = ex - cos(coreAngle) * coreR
        val cy = ey - sin(coreAngle) * coreR
        val dx = ex - cos(coreAngle + HALF_PI) * coreR
        val dy = ey - sin(coreAngle + HALF_PI) * coreR
        shapes.color = COLOR_TRACER_CORE
        shapes.triangle(ax, ay, bx, by, cx, cy)
        shapes.triangle(ax, ay, cx, cy, dx, dy)

        shapes.color = COLOR_ORB
        shapes.circle(ex, ey, er * 0.28f, 10)
    }

    private fun drawPlayerCursor(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        sim: ZoneSimulation,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        val cs = layout.cellSize
        val px = ox + (sim.player.position.x + 0.5f) * cs
        val py = oy + (layout.gridHeight - 0.5f - sim.player.position.y) * cs
        val r = cs * 0.62f

        val pulse = if (reducedMotion) 1f else 0.92f + 0.12f * sin(elapsedTime * 8f)
        scratchColor.set(COLOR_ACCENT_CYAN)
        scratchColor.a = 0.28f
        shapes.color = scratchColor
        shapes.circle(px, py, r * 1.55f * pulse, 16)

        val dir = sim.player.direction
        if (dir == Direction.NONE) {
            // Crisp neon diamond.
            shapes.color = COLOR_ACCENT_CYAN
            shapes.triangle(px, py + r * 1.05f, px - r * 1.05f, py, px, py - r * 1.05f)
            shapes.triangle(px, py + r * 1.05f, px, py - r * 1.05f, px + r * 1.05f, py)

            shapes.color = COLOR_PLAYER
            val ir = r * 0.65f
            shapes.triangle(px, py + ir, px - ir, py, px, py - ir)
            shapes.triangle(px, py + ir, px, py - ir, px + ir, py)
        } else {
            // Forward vector in Y-up world coordinates (grid dy=-1 is +Y upward).
            val fx = dir.dx.toFloat()
            val fy = -dir.dy.toFloat()
            val perpX = -fy
            val perpY = fx

            val tipX = px + fx * r * 1.25f
            val tipY = py + fy * r * 1.25f
            val leftX = px - fx * r * 0.85f + perpX * r * 0.95f
            val leftY = py - fy * r * 0.85f + perpY * r * 0.95f
            val rightX = px - fx * r * 0.85f - perpX * r * 0.95f
            val rightY = py - fy * r * 0.85f - perpY * r * 0.95f
            val notchX = px - fx * r * 0.30f
            val notchY = py - fy * r * 0.30f

            // Outer cyan chevron.
            shapes.color = COLOR_ACCENT_CYAN
            shapes.triangle(tipX, tipY, leftX, leftY, notchX, notchY)
            shapes.triangle(tipX, tipY, notchX, notchY, rightX, rightY)

            // Crisp bright white inner chevron core.
            val ir = r * 0.65f
            val iTipX = px + fx * ir * 1.15f
            val iTipY = py + fy * ir * 1.15f
            val iLeftX = px - fx * ir * 0.70f + perpX * ir * 0.80f
            val iLeftY = py - fy * ir * 0.70f + perpY * ir * 0.80f
            val iRightX = px - fx * ir * 0.70f - perpX * ir * 0.80f
            val iRightY = py - fy * ir * 0.70f - perpY * ir * 0.80f
            val iNotchX = px - fx * ir * 0.25f
            val iNotchY = py - fy * ir * 0.25f
            shapes.color = COLOR_PLAYER
            shapes.triangle(iTipX, iTipY, iLeftX, iLeftY, iNotchX, iNotchY)
            shapes.triangle(iTipX, iTipY, iNotchX, iNotchY, iRightX, iRightY)
        }
    }

    private fun drawShockwaves(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        ox: Float,
        oy: Float,
    ) {
        // Approximated with soft concentric ring segments via thin arc-quads or translucent glow circle.
        for (i in shockwaves.indices) {
            val s = shockwaves[i]
            if (!s.active) continue
            val t = (s.age / s.duration).coerceIn(0f, 1f)
            val eased = 1f - (1f - t) * (1f - t)
            val rad = s.maxRadius * eased
            val alpha = (1f - t) * 0.32f
            if (alpha <= 0.01f || rad <= 1f) continue

            scratchColor.set(s.color)
            scratchColor.a = alpha
            shapes.color = scratchColor
            val thickness = (layout.cellSize * 0.55f) * (1f - t * 0.5f)
            val segments = 28
            for (k in 0 until segments) {
                val a1 = k * (TWO_PI / segments)
                val a2 = (k + 1) * (TWO_PI / segments)
                val x1 = ox + s.localX + cos(a1) * rad
                val y1 = oy + s.localY + sin(a1) * rad
                val x2 = ox + s.localX + cos(a2) * rad
                val y2 = oy + s.localY + sin(a2) * rad
                shapes.rectLine(x1, y1, x2, y2, thickness)
            }
        }
    }

    private fun drawParticles(shapes: ShapeRenderer, ox: Float, oy: Float) {
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            val alpha = (1f - p.age / p.duration).coerceIn(0f, 1f)
            scratchColor.set(p.color)
            scratchColor.a = alpha
            shapes.color = scratchColor
            val size = p.size * (0.4f + 0.6f * alpha)
            shapes.circle(ox + p.x, oy + p.y, size, 8)
        }
    }

    private fun drawDangerVignette(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        sim: ZoneSimulation,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        if (sim.player.trail.isEmpty()) return
        val danger = maxOf(sim.dangerProximity.coerceIn(0f, 1f), dangerBoost)
        if (danger <= 0.05f) return

        val pulse = if (reducedMotion) 0.70f else 0.55f + 0.45f * sin(elapsedTime * 14f)
        val alpha = (danger * pulse * 0.36f).coerceIn(0f, 0.45f)
        val thickness = layout.cellSize * (0.9f + danger * 1.1f)

        scratchColor.set(COLOR_ORB).lerp(COLOR_TRACER, 0.35f)
        scratchColor.a = alpha
        shapes.color = scratchColor

        val bw = layout.boardWidth
        val bh = layout.boardHeight
        shapes.rect(ox, oy + bh - thickness, bw, thickness)
        shapes.rect(ox, oy, bw, thickness)
        shapes.rect(ox, oy + thickness, thickness, (bh - thickness * 2f).coerceAtLeast(0f))
        shapes.rect(ox + bw - thickness, oy + thickness, thickness, (bh - thickness * 2f).coerceAtLeast(0f))
    }

    private fun drawImpactFlash(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        ox: Float,
        oy: Float,
    ) {
        if (impactFlashAlpha <= 0.01f) return
        scratchColor.set(impactFlashColor)
        scratchColor.a = impactFlashAlpha
        shapes.color = scratchColor
        shapes.rect(ox, oy, layout.boardWidth, layout.boardHeight)
    }

    private fun drawBoardOutline(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        sim: ZoneSimulation,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ) {
        val danger = if (sim.player.trail.isNotEmpty()) {
            maxOf(sim.dangerProximity.coerceIn(0f, 1f), dangerBoost)
        } else {
            0f
        }
        val pulse = if (reducedMotion) 0.5f else 0.5f + 0.5f * sin(elapsedTime * 12f)

        shapes.begin(ShapeRenderer.ShapeType.Line)
        // Outer glow border.
        scratchColor.set(COLOR_BORDER_OUTLINE)
        if (danger > 0.1f) {
            scratchColor.lerp(COLOR_ORB, danger * pulse * 0.8f)
        }
        scratchColor.a = 0.35f
        shapes.color = scratchColor
        shapes.rect(ox - 2f, oy - 2f, layout.boardWidth + 4f, layout.boardHeight + 4f)

        // Crisp inner neon border.
        scratchColor.a = 0.95f
        shapes.color = scratchColor
        shapes.rect(ox, oy, layout.boardWidth, layout.boardHeight)
        shapes.end()
    }

    private fun drawFloatingTexts(
        batch: SpriteBatch,
        font: BitmapFont,
        ox: Float,
        oy: Float,
    ) {
        var anyActive = false
        for (i in floatingTexts.indices) {
            if (floatingTexts[i].active) {
                anyActive = true
                break
            }
        }
        if (!anyActive) return

        val prevScaleX = font.data.scaleX
        val prevScaleY = font.data.scaleY
        scratchColor2.set(font.color)

        batch.begin()
        for (i in floatingTexts.indices) {
            val ft = floatingTexts[i]
            if (!ft.active) continue
            val t = (ft.age / ft.duration).coerceIn(0f, 1f)
            val alpha = if (t < 0.7f) 1f else (1f - (t - 0.7f) / 0.3f).coerceIn(0f, 1f)

            font.data.setScale(ft.scale)
            glyphLayout.setText(font, ft.text)
            val tx = ox + ft.x - glyphLayout.width * 0.5f
            val ty = oy + ft.y + glyphLayout.height * 0.5f

            // Subtle dark shadow for contrast over bright claimed zones.
            font.setColor(0.03f, 0.05f, 0.10f, alpha * 0.85f)
            font.draw(batch, glyphLayout, tx + 1.5f, ty - 1.5f)

            font.setColor(ft.color.r, ft.color.g, ft.color.b, alpha)
            font.draw(batch, glyphLayout, tx, ty)
        }
        batch.end()

        font.data.setScale(prevScaleX, prevScaleY)
        font.color = scratchColor2
    }

    private fun stepEffects(dt: Float) {
        for (i in claimWaves.indices) {
            val w = claimWaves[i]
            if (!w.active) continue
            w.age += dt
            if (w.age >= w.duration) w.active = false
        }

        for (i in shockwaves.indices) {
            val s = shockwaves[i]
            if (!s.active) continue
            s.age += dt
            if (s.age >= s.duration) s.active = false
        }

        val damp = 0.08f.pow(dt)
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.duration) {
                p.active = false
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vx *= damp
                p.vy *= damp
            }
        }

        for (i in floatingTexts.indices) {
            val ft = floatingTexts[i]
            if (!ft.active) continue
            ft.age += dt
            if (ft.age >= ft.duration) {
                ft.active = false
            } else {
                ft.y += ft.vy * dt
            }
        }
    }

    private fun updateOrbHistories(enemies: List<EnemyState>, dt: Float) {
        activeOrbIds.clear()
        for (i in enemies.indices) {
            val e = enemies[i]
            if (e.type != EnemyType.ORB) continue
            activeOrbIds.add(e.id)
            var history = orbHistories[e.id]
            if (history == null) {
                history = OrbHistory()
                orbHistories[e.id] = history
            }
            history.sampleTimer += dt
            if (history.count == 0 || history.sampleTimer >= ORB_TRAIL_SAMPLE_SEC) {
                history.sampleTimer = 0f
                history.push(e.position.x, e.position.y)
            }
        }

        if (orbHistories.size > activeOrbIds.size) {
            staleOrbIds.clear()
            for (key in orbHistories.keys) {
                if (key !in activeOrbIds) {
                    staleOrbIds.add(key)
                }
            }
            for (i in staleOrbIds.indices) {
                orbHistories.remove(staleOrbIds[i])
            }
        }
    }

    private fun spawnClaimWave(
        event: SimEvent.ZoneCaptured,
        grid: ZoneGrid,
        reducedMotion: Boolean,
    ) {
        val wave = claimWaves[nextWaveSlot]
        nextWaveSlot = (nextWaveSlot + 1) % claimWaves.size

        val total = event.capturedCells.size + event.trailCells.size
        if (total == 0) {
            wave.active = false
            return
        }

        val cap = wave.cells.size
        var idx = 0
        var maxDist = 0f
        val cx = event.center.x
        val cy = event.center.y

        for (i in event.capturedCells.indices) {
            if (idx >= cap) break
            val p = event.capturedCells[i]
            if (grid.isValid(p.x, p.y)) {
                wave.cells[idx++] = (p.y shl 16) or (p.x and 0xFFFF)
                val d = hypot((p.x + 0.5f - cx).toDouble(), (p.y + 0.5f - cy).toDouble()).toFloat()
                if (d > maxDist) maxDist = d
            }
        }
        for (i in event.trailCells.indices) {
            if (idx >= cap) break
            val p = event.trailCells[i]
            if (grid.isValid(p.x, p.y)) {
                wave.cells[idx++] = (p.y shl 16) or (p.x and 0xFFFF)
                val d = hypot((p.x + 0.5f - cx).toDouble(), (p.y + 0.5f - cy).toDouble()).toFloat()
                if (d > maxDist) maxDist = d
            }
        }

        wave.cellCount = idx
        wave.centerX = cx
        wave.centerY = cy
        wave.maxDist = maxDist.coerceAtLeast(2f)
        wave.age = 0f
        wave.duration = if (reducedMotion) 0.24f else 0.55f
        wave.active = idx > 0
    }

    private fun spawnShockwave(
        localX: Float,
        localY: Float,
        maxRadius: Float,
        duration: Float,
        color: Color,
    ) {
        val s = shockwaves[nextShockwaveSlot]
        nextShockwaveSlot = (nextShockwaveSlot + 1) % shockwaves.size
        s.localX = localX
        s.localY = localY
        s.maxRadius = maxRadius
        s.age = 0f
        s.duration = duration
        s.color.set(color)
        s.active = true
    }

    private fun spawnBurst(
        localX: Float,
        localY: Float,
        count: Int,
        speed: Float,
        primaryColor: Color,
        secondaryColor: Color,
    ) {
        for (i in 0 until count) {
            val p = particles[nextParticleSlot]
            nextParticleSlot = (nextParticleSlot + 1) % particles.size
            val angle = Random.nextFloat() * TWO_PI
            val spd = speed * (0.35f + Random.nextFloat() * 0.75f)
            p.x = localX
            p.y = localY
            p.vx = cos(angle) * spd
            p.vy = sin(angle) * spd
            p.age = 0f
            p.duration = 0.30f + Random.nextFloat() * 0.30f
            p.size = 2.2f + Random.nextFloat() * 2.8f
            p.color.set(if (i % 2 == 0) primaryColor else secondaryColor)
            p.active = true
        }
    }

    private fun spawnFloatingText(
        text: String,
        localX: Float,
        localY: Float,
        scale: Float,
        color: Color,
    ) {
        val ft = floatingTexts[nextTextSlot]
        nextTextSlot = (nextTextSlot + 1) % floatingTexts.size
        ft.text = text
        ft.x = localX
        ft.y = localY
        ft.vy = 28f
        ft.age = 0f
        ft.duration = 0.95f
        ft.scale = scale
        ft.color.set(color)
        ft.active = true
    }

    private fun addTrauma(amount: Float) {
        trauma = (trauma + amount).coerceIn(0f, 1f)
    }

    private fun stepShake(dt: Float, reducedMotion: Boolean): Pair<Float, Float> {
        if (reducedMotion || trauma <= 0f) {
            trauma = 0f
            return 0f to 0f
        }
        trauma = (trauma - 2.6f * dt).coerceAtLeast(0f)
        val mag = trauma * trauma * MAX_SHAKE_OFFSET
        return ((Random.nextFloat() * 2f - 1f) * mag) to ((Random.nextFloat() * 2f - 1f) * mag)
    }

    private fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private class ClaimWave {
        val cells = IntArray(2400)
        var cellCount = 0
        var centerX = 0f
        var centerY = 0f
        var maxDist = 1f
        var age = 0f
        var duration = 0.55f
        var active = false
    }

    private class Shockwave {
        var localX = 0f
        var localY = 0f
        var maxRadius = 40f
        var age = 0f
        var duration = 0.45f
        val color = Color(1f, 1f, 1f, 1f)
        var active = false
    }

    private class Particle {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var age = 0f
        var duration = 0.45f
        var size = 3f
        val color = Color(1f, 1f, 1f, 1f)
        var active = false
    }

    private class FloatingText {
        var text = ""
        var x = 0f
        var y = 0f
        var vy = 26f
        var age = 0f
        var duration = 0.95f
        var scale = 1f
        val color = Color(1f, 1f, 1f, 1f)
        var active = false
    }

    private class OrbHistory {
        val xs = FloatArray(ORB_TRAIL_CAPACITY)
        val ys = FloatArray(ORB_TRAIL_CAPACITY)
        var count = 0
        var sampleTimer = 0f

        fun push(x: Float, y: Float) {
            if (count < ORB_TRAIL_CAPACITY) {
                xs[count] = x
                ys[count] = y
                count++
            } else {
                for (i in 0 until ORB_TRAIL_CAPACITY - 1) {
                    xs[i] = xs[i + 1]
                    ys[i] = ys[i + 1]
                }
                xs[ORB_TRAIL_CAPACITY - 1] = x
                ys[ORB_TRAIL_CAPACITY - 1] = y
            }
        }
    }

    companion object {
        private const val MAX_CLAIM_WAVES = 6
        private const val MAX_SHOCKWAVES = 10
        private const val MAX_PARTICLES = 160
        private const val MAX_FLOATING_TEXTS = 12
        private const val ORB_TRAIL_CAPACITY = 8
        private const val ORB_TRAIL_SAMPLE_SEC = 0.022f
        private const val MAX_SHAKE_OFFSET = 10f
        private const val TWO_PI = (PI * 2.0).toFloat()
        private const val HALF_PI = (PI * 0.5).toFloat()

        // Pixmap RGBA8888 hex constants (R, G, B, A).
        private const val RGBA_UNCLAIMED = 0x0B1020FF
        private const val RGBA_CLAIMED_FILL = 0x0B4A66FF
        private const val RGBA_CLAIMED_GRID = 0x0E5D7CFF
        private const val RGBA_CLAIMED_BEVEL = 0x18A8CEFF
        private const val RGBA_TRAIL_BASE = 0x0F766EFF
        private const val RGBA_BORDER = 0x157B9DFF

        private val COLOR_GRID_MAJOR = Color(0.14f, 0.22f, 0.36f, 0.24f)
        private val COLOR_BORDER_OUTLINE = Color.valueOf("22D3EE")
        private val COLOR_ACCENT_CYAN = Color.valueOf("22D3EE")
        private val COLOR_ACCENT_EMERALD = Color.valueOf("34D399")
        private val COLOR_TRAIL_GLOW = Color.valueOf("22D3EE")
        private val COLOR_TRAIL_CORE = Color.valueOf("A7F3D0")
        private val COLOR_WARN_BRIGHT = Color.valueOf("FDE68A")
        private val COLOR_ORB = Color.valueOf("FB7185")
        private val COLOR_ORB_CORE = Color.valueOf("FFF1F2")
        private val COLOR_TRACER = Color.valueOf("F59E0B")
        private val COLOR_TRACER_CORE = Color.valueOf("FDE68A")
        private val COLOR_PLAYER = Color.valueOf("F8FAFC")
        private val COLOR_TEXT_CYAN = Color.valueOf("67E8F9")
        private val COLOR_TEXT_GOLD = Color.valueOf("FDE047")
    }
}
