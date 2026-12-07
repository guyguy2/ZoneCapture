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
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 16-bit SNES/Neo-Geo arcade playfield and VFX renderer.
 * - Renders full-bleed cover-aspect SectorTheme backdrops.
 * - Maintains a 320x480 (8px/cell) offscreen Pixmap -> Texture updated incrementally on dirty cells
 *   with tiled 16-bit metallic claimed panels, raised bevel coastlines, and riveted border blocks.
 * - Animates multi-frame sprites for the plasma-cutter ship, bouncing orbs (with squash-and-stretch
 *   and motion ghosts), rotating buzzsaw tracers, and pooled 3-frame burst explosions.
 */
class BoardRenderer(
    private val sprites: ZoneSprites? = null,
) : Disposable {
    private var boardPixmap: Pixmap? = null
    private var boardTexture: Texture? = null
    private var cachedGridVersion: Long = -1L
    private var cachedSector: SectorTheme? = null
    private var cachedW: Int = -1
    private var cachedH: Int = -1
    private var forceFullBoardRedraw: Boolean = true
    private var prevCells: ByteArray = ByteArray(0)
    private var dirtyCells: BooleanArray = BooleanArray(0)

    private var elapsedTime: Float = 0f
    private var tracerAngle: Float = 0f
    private var playerVisualAngle: Float = 0f
    private var trailSparkTimer: Float = 0f
    private var trauma: Float = 0f
    private var hitStopTimer: Float = 0f
    private var dangerBoost: Float = 0f
    private var impactFlashAlpha: Float = 0f
    private val impactFlashColor = Color(1f, 0.44f, 0.52f, 0f)

    private val scratchColor = Color()
    private val scratchColor2 = Color()
    private val scratchSectorAccent = Color()
    private val scratchPlayerMetrics = PlayerMarkerMetrics()
    private val glyphLayout = GlyphLayout()

    private val claimWaves = Array(MAX_CLAIM_WAVES) { ClaimWave() }
    private var nextWaveSlot = 0

    private val shockwaves = Array(MAX_SHOCKWAVES) { Shockwave() }
    private var nextShockwaveSlot = 0

    private val spriteEffects = Array(MAX_SPRITE_EFFECTS) { SpriteEffect() }
    private var nextSpriteEffectSlot = 0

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
        worldW: Float = layout.originX * 2f + layout.boardWidth,
        worldH: Float = layout.originY + layout.boardHeight + 84f,
        fontScaleFactor: Float = 1f,
    ): Pair<Float, Float> {
        val clampedDt = dt.coerceIn(0f, 0.05f)
        elapsedTime += clampedDt

        val sector = SectorTheme.forLevel(sim.level)
        loadSectorAccent(sector, scratchSectorAccent)

        ingestEvents(events, layout, sim.grid, scratchSectorAccent, reducedMotion)

        val effectDt: Float
        if (hitStopTimer > 0f && !reducedMotion) {
            hitStopTimer = (hitStopTimer - clampedDt).coerceAtLeast(0f)
            effectDt = clampedDt * 0.15f
        } else {
            hitStopTimer = 0f
            effectDt = clampedDt
        }

        if (!reducedMotion) {
            tracerAngle += effectDt * 5.2f
            if (tracerAngle > TWO_PI) tracerAngle -= TWO_PI
        }
        dangerBoost = (dangerBoost - clampedDt * 2.2f).coerceAtLeast(0f)
        impactFlashAlpha = (impactFlashAlpha - clampedDt * 2.4f).coerceAtLeast(0f)

        updatePlayerVisualState(sim, layout, effectDt, reducedMotion)
        stepEffects(effectDt)

        val shakeOffset = stepShake(clampedDt, reducedMotion)
        val ox = layout.originX + shakeOffset.first
        val oy = layout.originY + shakeOffset.second

        if (sim.phase == GamePhase.PLAYING) {
            updateOrbHistories(sim.enemies, effectDt)
        } else if (sim.phase == GamePhase.READY) {
            orbHistories.clear()
        }

        // Pass 1: Full-bleed 16-bit sector backdrop + cached 320x480 16-bit board texture.
        ensureBoardTexture(sim.grid, sector)
        val bgTex = sprites?.backdropFor(sector)
        val texture = boardTexture
        if (bgTex != null || texture != null) {
            batch.begin()
            if (bgTex != null) {
                drawBackdropCover(batch, bgTex, worldW, worldH, tint = 0.85f)
            }
            if (texture != null) {
                batch.setColor(1f, 1f, 1f, 1f)
                batch.draw(texture, ox, oy, layout.boardWidth, layout.boardHeight)
            }
            batch.end()
        }

        // Re-enable GL_BLEND after SpriteBatch.end() before translucent ShapeRenderer draws.
        enableAlphaBlend()

        // Pass 2: Subtle structural grid lines, claim waves, plasma trail, shockwaves & enemy halos.
        drawGridLines(shapes, layout, ox, oy)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawClaimWaves(shapes, layout, scratchSectorAccent, ox, oy, reducedMotion)
        drawActiveTrail(shapes, layout, sim, scratchSectorAccent, ox, oy, reducedMotion)
        drawShockwaves(shapes, layout, ox, oy)
        drawEnemyAuras(shapes, layout, sim.enemies, ox, oy)
        shapes.end()

        // Pass 3: Animated 16-bit enemy sprites.
        var missingOrbSprite = false
        var missingTracerSprite = false
        batch.begin()
        if (!drawEnemySprites(batch, layout, sim.enemies, ox, oy, reducedMotion)) {
            missingOrbSprite = true
            missingTracerSprite = true
        }
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()

        // Pass 4: Fallback enemy vectors (if missing), danger vignette, impact flash & neon bezel.
        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (missingOrbSprite || missingTracerSprite) {
            drawFallbackEnemies(shapes, layout, sim.enemies, ox, oy, reducedMotion)
        }
        drawDangerVignette(shapes, layout, sim, ox, oy, reducedMotion)
        drawImpactFlash(shapes, layout, ox, oy)
        shapes.end()

        drawBoardOutline(shapes, layout, sim, scratchSectorAccent, ox, oy, reducedMotion)

        // Pass 5: Topmost high-contrast player visibility beacon, ship sprite, burst VFX & particles.
        val danger = if (sim.player.trail.isNotEmpty()) {
            maxOf(sim.dangerProximity.coerceIn(0f, 1f), dangerBoost)
        } else {
            0f
        }
        PlayerMarkerMath.fillMetrics(
            out = scratchPlayerMetrics,
            cellSize = layout.cellSize,
            gridX = sim.player.position.x,
            gridY = sim.player.position.y,
            gridWidth = layout.gridWidth,
            gridHeight = layout.gridHeight,
            dangerProximity = danger,
            elapsedTime = elapsedTime,
            reducedMotion = reducedMotion,
        )

        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawPlayerVisibilityBeacon(shapes, layout, sim, scratchPlayerMetrics, danger, ox, oy)
        shapes.end()

        var missingPlayerSprite = false
        batch.begin()
        if (!drawPlayerSprite(batch, layout, sim, scratchPlayerMetrics, ox, oy, reducedMotion)) {
            missingPlayerSprite = true
        }
        drawSpriteEffects(batch, ox, oy)
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()

        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (missingPlayerSprite) {
            drawPlayerCursor(shapes, layout, sim, ox, oy, reducedMotion)
        }
        drawParticles(shapes, ox, oy)
        shapes.end()

        // Pass 6: Floating combo / score popup text.
        drawFloatingTexts(batch, font, ox, oy, fontScaleFactor)

        enableAlphaBlend()
        return shakeOffset
    }

    fun resetEffects() {
        cachedGridVersion = -1L
        forceFullBoardRedraw = true
        playerVisualAngle = 0f
        trailSparkTimer = 0f
        trauma = 0f
        hitStopTimer = 0f
        dangerBoost = 0f
        impactFlashAlpha = 0f
        for (w in claimWaves) w.active = false
        for (s in shockwaves) s.active = false
        for (e in spriteEffects) e.active = false
        for (p in particles) p.active = false
        for (t in floatingTexts) t.active = false
        orbHistories.clear()
    }

    fun invalidateTexture() {
        boardTexture?.dispose()
        boardTexture = null
        cachedGridVersion = -1L
        forceFullBoardRedraw = true
    }

    override fun dispose() {
        boardTexture?.dispose()
        boardTexture = null
        boardPixmap?.dispose()
        boardPixmap = null
    }

    private fun updatePlayerVisualState(
        sim: ZoneSimulation,
        layout: BoardLayout,
        effectDt: Float,
        reducedMotion: Boolean,
    ) {
        val targetAngle = SpriteAnimMath.headingDegreesFor(sim.player.direction)
        if (sim.phase == GamePhase.READY || reducedMotion) {
            playerVisualAngle = targetAngle
        } else if (sim.player.direction != Direction.NONE) {
            playerVisualAngle = SpriteAnimMath.stepAngleDegrees(
                currentDeg = playerVisualAngle,
                targetDeg = targetAngle,
                maxDeltaDeg = 720f * effectDt,
            )
        }

        if (sim.phase == GamePhase.PLAYING &&
            sim.player.trail.isNotEmpty() &&
            sim.player.direction != Direction.NONE &&
            !reducedMotion
        ) {
            trailSparkTimer += effectDt
            if (trailSparkTimer >= 0.035f) {
                trailSparkTimer = 0f
                val cs = layout.cellSize
                val fx = sim.player.direction.dx.toFloat()
                val fy = -sim.player.direction.dy.toFloat()
                val px = (sim.player.position.x + 0.5f) * cs - fx * cs * 0.75f
                val py = (layout.gridHeight - 0.5f - sim.player.position.y) * cs - fy * cs * 0.75f
                spawnDirectionalSpark(px, py, -fx, -fy, cs)
            }
        } else {
            trailSparkTimer = 0f
        }
    }

    private fun ingestEvents(
        events: List<SimEvent>,
        layout: BoardLayout,
        grid: ZoneGrid,
        sectorAccent: Color,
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
                        spawnShockwave(cx, cy, ringRadius, 0.48f, sectorAccent)
                        spawnSpriteEffect(cx, cy, layout.cellSize * 6.5f, 0.34f, sectorAccent)
                        val count = if (reducedMotion) 8 else 28
                        spawnBurst(cx, cy, count, layout.cellSize * 12f, sectorAccent, COLOR_TEXT_GOLD)
                        if (!reducedMotion && (event.percentGain >= 14 || event.comboMultiplier >= 2f)) {
                            addTrauma(0.24f)
                        }
                    } else if (!reducedMotion && event.capturedCells.isNotEmpty()) {
                        spawnBurst(cx, cy, 8, layout.cellSize * 7f, sectorAccent, COLOR_ACCENT_EMERALD)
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
                        localX = cx.coerceIn(68f, layout.boardWidth - 68f),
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
                    spawnSpriteEffect(ix, iy, layout.cellSize * 7.8f, 0.38f, COLOR_ORB)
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
                    spawnSpriteEffect(cx, cy, layout.cellSize * 9.0f, 0.42f, COLOR_ACCENT_EMERALD)
                    spawnSpriteEffect(cx * 0.55f, cy * 1.25f, layout.cellSize * 6.5f, 0.38f, COLOR_TEXT_GOLD)
                    spawnSpriteEffect(cx * 1.45f, cy * 0.75f, layout.cellSize * 6.5f, 0.38f, sectorAccent)
                    spawnBurst(
                        cx,
                        cy,
                        if (reducedMotion) 10 else 42,
                        layout.cellSize * 18f,
                        COLOR_ACCENT_EMERALD,
                        COLOR_TEXT_GOLD,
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

    private fun drawBackdropCover(
        batch: SpriteBatch,
        tex: Texture,
        worldW: Float,
        worldH: Float,
        tint: Float,
    ) {
        val scale = max(worldW / tex.width.toFloat(), worldH / tex.height.toFloat())
        val drawW = tex.width * scale
        val drawH = tex.height * scale
        val drawX = (worldW - drawW) * 0.5f
        val drawY = (worldH - drawH) * 0.5f
        batch.setColor(tint, tint, tint, 1f)
        batch.draw(tex, drawX, drawY, drawW, drawH)
        batch.setColor(1f, 1f, 1f, 1f)
    }

    private fun ensureBoardTexture(grid: ZoneGrid, sector: SectorTheme) {
        val w = grid.width
        val h = grid.height
        val total = w * h

        if (boardPixmap == null || cachedW != w || cachedH != h) {
            boardTexture?.dispose()
            boardTexture = null
            boardPixmap?.dispose()
            boardPixmap = Pixmap(w * CELL_PX, h * CELL_PX, Pixmap.Format.RGBA8888)
            cachedW = w
            cachedH = h
            prevCells = ByteArray(total)
            dirtyCells = BooleanArray(total)
            cachedGridVersion = -1L
            forceFullBoardRedraw = true
        }

        val pixmap = boardPixmap ?: return
        var texture = boardTexture
        if (texture == null) {
            val created = Texture(PixmapTextureData(pixmap, null, false, false, true)).apply {
                setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
            }
            boardTexture = created
            texture = created
            cachedGridVersion = -1L
            forceFullBoardRedraw = true
        }

        if (!forceFullBoardRedraw && cachedGridVersion == grid.version && cachedSector == sector) {
            return
        }

        val fullRedraw = forceFullBoardRedraw || cachedSector != sector || prevCells.size != total
        if (fullRedraw) {
            dirtyCells.fill(true)
        } else {
            dirtyCells.fill(false)
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    val idx = row + x
                    if (grid.cells[idx] != prevCells[idx]) {
                        dirtyCells[idx] = true
                        if (x > 0) dirtyCells[idx - 1] = true
                        if (x + 1 < w) dirtyCells[idx + 1] = true
                        if (y > 0) dirtyCells[idx - w] = true
                        if (y + 1 < h) dirtyCells[idx + w] = true
                    }
                }
            }
        }

        val tilePixmap = sprites?.claimedTileFor(sector)
        val dotRgba = (sector.borderRgba and 0xFFFFFF00.toInt()) or 0x55
        pixmap.blending = Pixmap.Blending.None

        for (y in 0 until h) {
            val row = y * w
            val py = y * CELL_PX
            for (x in 0 until w) {
                val idx = row + x
                if (!dirtyCells[idx]) continue
                dirtyCells[idx] = false
                val px = x * CELL_PX

                when (grid.get(x, y)) {
                    CellType.UNCLAIMED -> {
                        pixmap.setColor(sector.unclaimedRgba)
                        pixmap.fillRectangle(px, py, CELL_PX, CELL_PX)
                        if (x % 5 == 0 && y % 5 == 0) {
                            pixmap.drawPixel(px + 3, py + 3, dotRgba)
                        }
                    }

                    CellType.BORDER -> {
                        pixmap.setColor(sector.borderRgba)
                        pixmap.fillRectangle(px, py, CELL_PX, CELL_PX)
                        pixmap.setColor(sector.highlightRgba)
                        pixmap.drawLine(px, py, px + CELL_PX - 1, py)
                        pixmap.drawLine(px, py, px, py + CELL_PX - 1)
                        pixmap.setColor(sector.bevelDarkRgba)
                        pixmap.drawLine(px, py + CELL_PX - 1, px + CELL_PX - 1, py + CELL_PX - 1)
                        pixmap.drawLine(px + CELL_PX - 1, py, px + CELL_PX - 1, py + CELL_PX - 1)
                        if ((x + y) % 2 == 0) {
                            pixmap.setColor(sector.highlightRgba)
                            pixmap.fillRectangle(px + 3, py + 3, 2, 2)
                        }
                    }

                    CellType.TRAIL -> {
                        pixmap.setColor(RGBA_TRAIL_BASE)
                        pixmap.fillRectangle(px, py, CELL_PX, CELL_PX)
                    }

                    CellType.CLAIMED -> {
                        if (tilePixmap != null) {
                            val srcX = px % tilePixmap.width
                            val srcY = py % tilePixmap.height
                            pixmap.drawPixmap(tilePixmap, px, py, srcX, srcY, CELL_PX, CELL_PX)
                        } else {
                            pixmap.setColor(sector.borderRgba)
                            pixmap.fillRectangle(px, py, CELL_PX, CELL_PX)
                        }

                        // Raised 16-bit SNES bevel coastline against unclaimed/trail cells.
                        if (isUnclaimedOrTrail(grid, x, y - 1)) {
                            pixmap.setColor(sector.highlightRgba)
                            pixmap.drawLine(px, py, px + CELL_PX - 1, py)
                            pixmap.setColor(sector.accentRimRgba)
                            pixmap.drawLine(px, py + 1, px + CELL_PX - 1, py + 1)
                        }
                        if (isUnclaimedOrTrail(grid, x - 1, y)) {
                            pixmap.setColor(sector.highlightRgba)
                            pixmap.drawLine(px, py, px, py + CELL_PX - 1)
                        }
                        if (isUnclaimedOrTrail(grid, x, y + 1)) {
                            pixmap.setColor(sector.bevelDarkRgba)
                            pixmap.drawLine(px, py + CELL_PX - 1, px + CELL_PX - 1, py + CELL_PX - 1)
                            pixmap.setColor(sector.accentRimRgba)
                            pixmap.drawLine(px, py + CELL_PX - 2, px + CELL_PX - 1, py + CELL_PX - 2)
                        }
                        if (isUnclaimedOrTrail(grid, x + 1, y)) {
                            pixmap.setColor(sector.bevelDarkRgba)
                            pixmap.drawLine(px + CELL_PX - 1, py, px + CELL_PX - 1, py + CELL_PX - 1)
                            pixmap.setColor(sector.accentRimRgba)
                            pixmap.drawLine(px + CELL_PX - 2, py, px + CELL_PX - 2, py + CELL_PX - 1)
                        }
                    }
                }
            }
        }

        grid.cells.copyInto(prevCells)
        texture.load(texture.textureData)
        cachedGridVersion = grid.version
        cachedSector = sector
        forceFullBoardRedraw = false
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
        sectorAccent: Color,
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
                    scratchColor.set(sectorAccent)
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
                        scratchColor.set(sectorAccent)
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
        sectorAccent: Color,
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

        scratchColor.set(sectorAccent).lerp(COLOR_ORB, danger * 0.85f)
        scratchColor.a = 0.44f * pulse
        scratchColor2.set(COLOR_TRAIL_CORE).lerp(COLOR_WARN_BRIGHT, danger * 0.7f)
        scratchColor2.a = 0.96f

        val outerWidth = cs * 0.74f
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

        // Traveling plasma energy pulse nodes rushing along the trail toward the ship.
        if (!reducedMotion && trail.size >= 2) {
            val phase = (elapsedTime * 6.5f) % 4f
            shapes.color = Color.WHITE
            for (i in trail.indices) {
                if (((i - phase.toInt()) and 3) == 0) {
                    val p = trail[i]
                    val nx = ox + (p.x + 0.5f) * cs
                    val ny = oy + (gh - 0.5f - p.y) * cs
                    shapes.circle(nx, ny, cs * 0.24f, 8)
                }
            }
        }
    }

    private fun drawEnemyAuras(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        enemies: List<EnemyState>,
        ox: Float,
        oy: Float,
    ) {
        val cs = layout.cellSize
        val gh = layout.gridHeight

        for (i in enemies.indices) {
            val enemy = enemies[i]
            val ex = ox + enemy.position.x * cs
            val ey = oy + (gh - enemy.position.y) * cs
            val er = (enemy.radius * cs).coerceAtLeast(cs * 0.42f)
            if (enemy.type == EnemyType.ORB) {
                scratchColor.set(COLOR_ORB)
                scratchColor.a = 0.22f
                shapes.color = scratchColor
                shapes.circle(ex, ey, er * 1.9f, 16)
            } else {
                scratchColor.set(COLOR_TRACER)
                scratchColor.a = 0.22f
                shapes.color = scratchColor
                shapes.circle(ex, ey, er * 1.85f, 16)
            }
        }
    }

    private fun drawPlayerVisibilityBeacon(
        shapes: ShapeRenderer,
        layout: BoardLayout,
        sim: ZoneSimulation,
        metrics: PlayerMarkerMetrics,
        danger: Float,
        ox: Float,
        oy: Float,
    ) {
        val cs = layout.cellSize
        val px = ox + (sim.player.position.x + 0.5f) * cs
        val py = oy + (layout.gridHeight - 0.5f - sim.player.position.y) * cs

        // 1. Outer soft beacon glow
        scratchColor.set(COLOR_PLAYER_GLOW).lerp(COLOR_ORB, danger * 0.75f)
        scratchColor.a = metrics.outerGlowAlpha
        shapes.color = scratchColor
        shapes.circle(px, py, metrics.outerGlowRadius, 24)

        // 2. Dark outer collar so bright ring stays sharp against pale sector borders
        scratchColor.set(COLOR_PLAYER_RIM_DARK)
        scratchColor.a = 0.92f
        shapes.color = scratchColor
        shapes.circle(px, py, metrics.outerRimRadius, 24)

        // 3. Crisp bright contrast ring
        scratchColor.set(COLOR_PLAYER_RING)
        if (danger > 0.35f) {
            scratchColor.lerp(COLOR_ORB, ((danger - 0.35f) / 0.65f).coerceIn(0f, 1f) * 0.65f)
        }
        scratchColor.a = 0.98f
        shapes.color = scratchColor
        shapes.circle(px, py, metrics.contrastRingRadius, 24)

        // 4. Inner dark backing plate directly behind the ship silhouette
        scratchColor.set(COLOR_PLAYER_BACKING_DARK)
        scratchColor.a = 0.86f
        shapes.color = scratchColor
        shapes.circle(px, py, metrics.innerBackingRadius, 24)

        // 5. Four cardinal locator ticks with dark shadow strokes underneath bright strokes
        val innerR = metrics.reticleTickInnerRadius
        val outerR = metrics.reticleTickOuterRadius
        val tickW = metrics.reticleTickWidth
        val shadowW = tickW + 2.4f

        scratchColor.set(COLOR_PLAYER_RIM_DARK)
        scratchColor.a = metrics.reticleTickAlpha * 0.85f
        shapes.color = scratchColor
        shapes.rectLine(px, py + innerR, px, py + outerR, shadowW)
        shapes.rectLine(px, py - innerR, px, py - outerR, shadowW)
        shapes.rectLine(px - innerR, py, px - outerR, py, shadowW)
        shapes.rectLine(px + innerR, py, px + outerR, py, shadowW)

        scratchColor.set(COLOR_PLAYER_RING)
        scratchColor.a = metrics.reticleTickAlpha
        shapes.color = scratchColor
        shapes.rectLine(px, py + innerR, px, py + outerR, tickW)
        shapes.rectLine(px, py - innerR, px, py - outerR, tickW)
        shapes.rectLine(px - innerR, py, px - outerR, py, tickW)
        shapes.rectLine(px + innerR, py, px + outerR, py, tickW)
    }

    private fun drawEnemySprites(
        batch: SpriteBatch,
        layout: BoardLayout,
        enemies: List<EnemyState>,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ): Boolean {
        val sp = sprites ?: return false
        val orbFrameCount = sp.orbFrames.size
        val tracerFrameCount = sp.tracerFrames.size
        if (orbFrameCount == 0 || tracerFrameCount == 0) return false

        val cs = layout.cellSize
        val gh = layout.gridHeight

        for (i in enemies.indices) {
            val enemy = enemies[i]
            val ex = ox + enemy.position.x * cs
            val ey = oy + (gh - enemy.position.y) * cs
            val er = (enemy.radius * cs).coerceAtLeast(cs * 0.42f)

            if (enemy.type == EnemyType.ORB) {
                val frameIdx = if (reducedMotion) 0 else SpriteAnimMath.pingPongFrame(elapsedTime, 10f, orbFrameCount, enemy.id)
                val tex = sp.orbFrames[frameIdx] ?: return false
                val size = er * 2.85f

                // Motion afterimage ghosts
                val history = orbHistories[enemy.id]
                if (history != null && history.count > 1 && !reducedMotion) {
                    val step = if (history.count > 4) 2 else 1
                    var k = 0
                    while (k < history.count - 1) {
                        val t = (k + 1).toFloat() / history.count.toFloat()
                        val tx = ox + history.xs[k] * cs
                        val ty = oy + (gh - history.ys[k]) * cs
                        val gSize = size * (0.55f + 0.35f * t)
                        batch.setColor(1f, 0.45f, 0.35f, t * 0.34f)
                        batch.draw(tex, tx - gSize * 0.5f, ty - gSize * 0.5f, gSize, gSize)
                        k += step
                    }
                }

                val bFrac = if (!reducedMotion && history != null) (history.bounceTimer / BOUNCE_DURATION_SEC).coerceIn(0f, 1f) else 0f
                val squashX = 1f + 0.24f * bFrac
                val squashY = 1f - 0.20f * bFrac
                val spinDir = if (enemy.velocity.x >= 0f) -1f else 1f
                val rotDeg = if (reducedMotion) 0f else elapsedTime * 110f * spinDir

                batch.setColor(1f, 1f, 1f, 1f)
                drawCenteredRotatedScaled(batch, tex, ex, ey, size, squashX, squashY, rotDeg)
            } else {
                val frameIdx = if (reducedMotion) 0 else SpriteAnimMath.loopFrame(elapsedTime, 14f, tracerFrameCount, enemy.id)
                val tex = sp.tracerFrames[frameIdx] ?: return false
                val size = er * 2.90f
                val rotDeg = if (reducedMotion) 0f else (tracerAngle * RAD_TO_DEG)
                batch.setColor(1f, 1f, 1f, 1f)
                drawCenteredRotatedScaled(batch, tex, ex, ey, size, 1f, 1f, rotDeg)
            }
        }
        return true
    }

    private fun drawPlayerSprite(
        batch: SpriteBatch,
        layout: BoardLayout,
        sim: ZoneSimulation,
        metrics: PlayerMarkerMetrics,
        ox: Float,
        oy: Float,
        reducedMotion: Boolean,
    ): Boolean {
        val sp = sprites ?: return false
        val isMoving = sim.player.direction != Direction.NONE
        val tex = if (isMoving) {
            val idx = if (reducedMotion) 0 else SpriteAnimMath.loopFrame(elapsedTime, 12f, sp.playerThrustFrames.size)
            sp.playerThrustFrames[idx] ?: sp.playerIdle
        } else {
            sp.playerIdle
        } ?: return false

        val cs = layout.cellSize
        val px = ox + (sim.player.position.x + 0.5f) * cs
        val py = oy + (layout.gridHeight - 0.5f - sim.player.position.y) * cs
        val size = metrics.spriteSize

        val hoverScale = if (!isMoving && !reducedMotion) {
            1f + 0.045f * sin(elapsedTime * 5f)
        } else {
            1f
        }

        val danger = if (sim.player.trail.isNotEmpty()) maxOf(sim.dangerProximity, dangerBoost) else 0f
        if (danger > 0.35f) {
            val flash = if (reducedMotion) 0.5f else 0.5f + 0.5f * sin(elapsedTime * 18f)
            batch.setColor(1f, 1f - 0.45f * flash, 1f - 0.55f * flash, 1f)
        } else {
            batch.setColor(1f, 1f, 1f, 1f)
        }

        drawCenteredRotatedScaled(batch, tex, px, py, size, hoverScale, hoverScale, playerVisualAngle)
        batch.setColor(1f, 1f, 1f, 1f)
        return true
    }

    private fun drawSpriteEffects(batch: SpriteBatch, ox: Float, oy: Float) {
        val frames = sprites?.burstFrames ?: return
        if (frames.isEmpty()) return
        for (i in spriteEffects.indices) {
            val fx = spriteEffects[i]
            if (!fx.active) continue
            val t = (fx.age / fx.duration).coerceIn(0f, 1f)
            val idx = (t * frames.size).toInt().coerceIn(0, frames.size - 1)
            val tex = frames[idx] ?: continue
            val scale = 0.55f + 0.65f * t
            val size = fx.maxSize * scale
            val alpha = if (t < 0.72f) 1f else ((1f - t) / 0.28f).coerceIn(0f, 1f)
            batch.setColor(fx.color.r, fx.color.g, fx.color.b, alpha)
            batch.draw(tex, ox + fx.localX - size * 0.5f, oy + fx.localY - size * 0.5f, size, size)
        }
    }

    private fun drawCenteredRotatedScaled(
        batch: SpriteBatch,
        tex: Texture,
        cx: Float,
        cy: Float,
        size: Float,
        scaleX: Float,
        scaleY: Float,
        angleDeg: Float,
    ) {
        val half = size * 0.5f
        batch.draw(
            tex,
            cx - half,
            cy - half,
            half,
            half,
            size,
            size,
            scaleX,
            scaleY,
            angleDeg,
            0,
            0,
            tex.width,
            tex.height,
            false,
            false,
        )
    }

    private fun drawFallbackEnemies(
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
        val baseAngle = if (reducedMotion) 0f else tracerAngle
        val outerR = er * 1.38f
        val innerR = er * 0.56f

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
        shapes.color = COLOR_TRACER_CORE
        shapes.circle(ex, ey, er * 0.48f, 12)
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
            val outlineR = r * 1.24f
            shapes.color = COLOR_PLAYER_RIM_DARK
            shapes.triangle(px, py + outlineR, px - outlineR, py, px, py - outlineR)
            shapes.triangle(px, py + outlineR, px, py - outlineR, px + outlineR, py)

            shapes.color = COLOR_ACCENT_CYAN
            shapes.triangle(px, py + r * 1.05f, px - r * 1.05f, py, px, py - r * 1.05f)
            shapes.triangle(px, py + r * 1.05f, px, py - r * 1.05f, px + r * 1.05f, py)

            shapes.color = COLOR_PLAYER
            val ir = r * 0.65f
            shapes.triangle(px, py + ir, px - ir, py, px, py - ir)
            shapes.triangle(px, py + ir, px, py - ir, px + ir, py)
        } else {
            val fx = dir.dx.toFloat()
            val fy = -dir.dy.toFloat()
            val perpX = -fy
            val perpY = fx

            val outTipX = px + fx * r * 1.45f
            val outTipY = py + fy * r * 1.45f
            val outLeftX = px - fx * r * 1.02f + perpX * r * 1.14f
            val outLeftY = py - fy * r * 1.02f + perpY * r * 1.14f
            val outRightX = px - fx * r * 1.02f - perpX * r * 1.14f
            val outRightY = py - fy * r * 1.02f - perpY * r * 1.14f
            val outNotchX = px - fx * r * 0.40f
            val outNotchY = py - fy * r * 0.40f

            shapes.color = COLOR_PLAYER_RIM_DARK
            shapes.triangle(outTipX, outTipY, outLeftX, outLeftY, outNotchX, outNotchY)
            shapes.triangle(outTipX, outTipY, outNotchX, outNotchY, outRightX, outRightY)

            val tipX = px + fx * r * 1.25f
            val tipY = py + fy * r * 1.25f
            val leftX = px - fx * r * 0.85f + perpX * r * 0.95f
            val leftY = py - fy * r * 0.85f + perpY * r * 0.95f
            val rightX = px - fx * r * 0.85f - perpX * r * 0.95f
            val rightY = py - fy * r * 0.85f - perpY * r * 0.95f
            val notchX = px - fx * r * 0.30f
            val notchY = py - fy * r * 0.30f

            shapes.color = COLOR_ACCENT_CYAN
            shapes.triangle(tipX, tipY, leftX, leftY, notchX, notchY)
            shapes.triangle(tipX, tipY, notchX, notchY, rightX, rightY)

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
        sectorAccent: Color,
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
        scratchColor.set(sectorAccent)
        if (danger > 0.1f) {
            scratchColor.lerp(COLOR_ORB, danger * pulse * 0.8f)
        }
        scratchColor.a = 0.38f
        shapes.color = scratchColor
        shapes.rect(ox - 2f, oy - 2f, layout.boardWidth + 4f, layout.boardHeight + 4f)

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
        fontScaleFactor: Float,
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

            font.data.setScale(ft.scale * fontScaleFactor)
            glyphLayout.setText(font, ft.text)
            val tx = ox + ft.x - glyphLayout.width * 0.5f
            val ty = oy + ft.y + glyphLayout.height * 0.5f

            font.setColor(0.03f, 0.05f, 0.10f, alpha * 0.90f)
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

        for (i in spriteEffects.indices) {
            val fx = spriteEffects[i]
            if (!fx.active) continue
            fx.age += dt
            if (fx.age >= fx.duration) fx.active = false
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
            if ((history.prevVx != 0f && e.velocity.x * history.prevVx < 0f) ||
                (history.prevVy != 0f && e.velocity.y * history.prevVy < 0f)
            ) {
                history.bounceTimer = BOUNCE_DURATION_SEC
            } else {
                history.bounceTimer = (history.bounceTimer - dt).coerceAtLeast(0f)
            }
            history.prevVx = e.velocity.x
            history.prevVy = e.velocity.y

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

    private fun spawnSpriteEffect(
        localX: Float,
        localY: Float,
        maxSize: Float,
        duration: Float,
        color: Color,
    ) {
        val fx = spriteEffects[nextSpriteEffectSlot]
        nextSpriteEffectSlot = (nextSpriteEffectSlot + 1) % spriteEffects.size
        fx.localX = localX
        fx.localY = localY
        fx.maxSize = maxSize
        fx.age = 0f
        fx.duration = duration
        fx.color.set(color)
        fx.active = true
    }

    private fun spawnDirectionalSpark(
        localX: Float,
        localY: Float,
        dirX: Float,
        dirY: Float,
        cellSize: Float,
    ) {
        val p = particles[nextParticleSlot]
        nextParticleSlot = (nextParticleSlot + 1) % particles.size
        val spread = (Random.nextFloat() * 2f - 1f) * 0.65f
        val speed = cellSize * (4f + Random.nextFloat() * 6f)
        p.x = localX
        p.y = localY
        p.vx = (dirX - dirY * spread) * speed
        p.vy = (dirY + dirX * spread) * speed
        p.age = 0f
        p.duration = 0.16f + Random.nextFloat() * 0.12f
        p.size = 1.6f + Random.nextFloat() * 1.4f
        p.color.set(if (Random.nextBoolean()) COLOR_ACCENT_CYAN else COLOR_TEXT_GOLD)
        p.active = true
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

    private fun loadSectorAccent(sector: SectorTheme, out: Color) {
        when (sector) {
            SectorTheme.CYBER_GRID -> out.set(COLOR_ACCENT_CYAN)
            SectorTheme.EMERALD_NEXUS -> out.set(COLOR_ACCENT_EMERALD)
            SectorTheme.SOLAR_FORGE -> out.set(COLOR_TRACER)
            SectorTheme.NEBULA_CORE -> out.set(COLOR_SECTOR_NEBULA)
        }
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

    private class SpriteEffect {
        var localX = 0f
        var localY = 0f
        var maxSize = 48f
        var age = 0f
        var duration = 0.36f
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
        var prevVx = 0f
        var prevVy = 0f
        var bounceTimer = 0f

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
        private const val CELL_PX = 8
        private const val MAX_CLAIM_WAVES = 6
        private const val MAX_SHOCKWAVES = 10
        private const val MAX_SPRITE_EFFECTS = 16
        private const val MAX_PARTICLES = 160
        private const val MAX_FLOATING_TEXTS = 12
        private const val ORB_TRAIL_CAPACITY = 8
        private const val ORB_TRAIL_SAMPLE_SEC = 0.022f
        private const val BOUNCE_DURATION_SEC = 0.14f
        private const val MAX_SHAKE_OFFSET = 10f
        private const val TWO_PI = (PI * 2.0).toFloat()
        private const val RAD_TO_DEG = (180.0 / PI).toFloat()

        private const val RGBA_TRAIL_BASE = 0x0A2538E6

        private val COLOR_GRID_MAJOR = Color(0.14f, 0.22f, 0.36f, 0.14f)
        private val COLOR_ACCENT_CYAN = Color.valueOf("22D3EE")
        private val COLOR_ACCENT_EMERALD = Color.valueOf("34D399")
        private val COLOR_SECTOR_NEBULA = Color.valueOf("818CF8")
        private val COLOR_TRAIL_CORE = Color.valueOf("A7F3D0")
        private val COLOR_WARN_BRIGHT = Color.valueOf("FDE68A")
        private val COLOR_ORB = Color.valueOf("FB7185")
        private val COLOR_ORB_CORE = Color.valueOf("FFF1F2")
        private val COLOR_TRACER = Color.valueOf("F59E0B")
        private val COLOR_TRACER_CORE = Color.valueOf("FDE68A")
        private val COLOR_PLAYER = Color.valueOf("F8FAFC")
        private val COLOR_PLAYER_GLOW = Color.valueOf("E0F2FE")
        private val COLOR_PLAYER_RING = Color.valueOf("FFFFFF")
        private val COLOR_PLAYER_RIM_DARK = Color(0.016f, 0.027f, 0.067f, 1f)
        private val COLOR_PLAYER_BACKING_DARK = Color(0.024f, 0.043f, 0.094f, 1f)
        private val COLOR_TEXT_CYAN = Color.valueOf("67E8F9")
        private val COLOR_TEXT_GOLD = Color.valueOf("FDE047")
    }
}
