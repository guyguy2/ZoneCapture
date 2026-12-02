package com.happypuppy.zonecapture.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.Disposable
import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Difficulty
import com.happypuppy.zonecapture.core.GamePhase
import com.happypuppy.zonecapture.core.ZoneSimulation
import com.happypuppy.zonecapture.data.GameSettings
import com.happypuppy.zonecapture.render.BoardLayout
import com.happypuppy.zonecapture.render.SectorTheme
import com.happypuppy.zonecapture.render.SpriteAnimMath
import com.happypuppy.zonecapture.render.ZoneSprites
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class ScreenRoute {
    TITLE,
    PLAYING,
    SETTINGS,
    ABOUT,
}

sealed interface UiAction {
    data object StartGame : UiAction
    data object ResumeGame : UiAction
    data object RestartGame : UiAction
    data object NextLevel : UiAction
    data object OpenSettings : UiAction
    data object CloseSettings : UiAction
    data object OpenAbout : UiAction
    data object CloseAbout : UiAction
    data object BackToTitle : UiAction
    data object ToggleSound : UiAction
    data object ToggleMusic : UiAction
    data object ToggleHaptics : UiAction
    data object ToggleReducedMotion : UiAction
    data object CycleDifficulty : UiAction
    data object ToggleControlMode : UiAction
    data object RateApp : UiAction
}

object GameUiPalette {
    val BG_CANVAS: Color = Color.valueOf("0B1020")
    val SURFACE_HUD: Color = Color(0.067f, 0.094f, 0.173f, 0.95f)
    val SURFACE_CARD: Color = Color(0.067f, 0.094f, 0.173f, 0.96f)
    val SURFACE_ELEVATED: Color = Color.valueOf("18223D")
    val BORDER_SUBTLE: Color = Color.valueOf("2B3A5C")
    val SCRIM_MODAL: Color = Color(0.027f, 0.043f, 0.086f, 0.72f)

    val TEXT_PRIMARY: Color = Color.valueOf("F8FAFC")
    val TEXT_SECONDARY: Color = Color.valueOf("94A3B8")

    val ACCENT_PRIMARY: Color = Color.valueOf("22D3EE")
    val ACCENT_WARN: Color = Color.valueOf("F59E0B")
    val ACCENT_DANGER: Color = Color.valueOf("FB7185")
    val ACCENT_SUCCESS: Color = Color.valueOf("34D399")

    val SUCCESS_TINT: Color = Color(0.204f, 0.827f, 0.600f, 0.18f)
    val PRIMARY_TINT: Color = Color(0.133f, 0.827f, 0.933f, 0.16f)
}

data class HitRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h
}

object GameUiPrimitives {
    var fontScaleFactor: Float = 1f

    fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    fun drawRoundedRectFilled(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Color,
    ) {
        if (w <= 0f || h <= 0f) return
        val r = radius.coerceAtMost(minOf(w, h) * 0.5f).coerceAtLeast(0f)
        shapes.color = color
        if (r <= 0.5f) {
            shapes.rect(x, y, w, h)
            return
        }
        shapes.rect(x + r, y, w - 2f * r, h)
        shapes.rect(x, y + r, r, h - 2f * r)
        shapes.rect(x + w - r, y + r, r, h - 2f * r)
        shapes.circle(x + r, y + r, r, 16)
        shapes.circle(x + w - r, y + r, r, 16)
        shapes.circle(x + r, y + h - r, r, 16)
        shapes.circle(x + w - r, y + h - r, r, 16)
    }

    fun drawRoundedRectBordered(
        shapes: ShapeRenderer,
        rect: HitRect,
        radius: Float,
        fill: Color,
        border: Color,
        borderWidth: Float = 1.5f,
    ) {
        drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, radius, border)
        val inset = borderWidth
        val innerW = (rect.w - inset * 2f).coerceAtLeast(1f)
        val innerH = (rect.h - inset * 2f).coerceAtLeast(1f)
        val innerR = (radius - inset).coerceAtLeast(1f)
        if (fill.a < 0.9f) {
            drawRoundedRectFilled(
                shapes,
                rect.x + inset,
                rect.y + inset,
                innerW,
                innerH,
                innerR,
                GameUiPalette.BG_CANVAS,
            )
        }
        drawRoundedRectFilled(
            shapes,
            rect.x + inset,
            rect.y + inset,
            innerW,
            innerH,
            innerR,
            fill,
        )
    }

    fun drawModalBackdropAndCard(
        shapes: ShapeRenderer,
        worldW: Float,
        worldH: Float,
        card: HitRect,
        accentBorder: Color = GameUiPalette.ACCENT_PRIMARY,
    ) {
        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SCRIM_MODAL
        shapes.rect(0f, 0f, worldW, worldH)
        drawRoundedRectFilled(shapes, card.x - 2f, card.y - 2f, card.w + 4f, card.h + 4f, 18f, accentBorder)
        drawRoundedRectFilled(shapes, card.x, card.y, card.w, card.h, 16f, GameUiPalette.SURFACE_CARD)
        shapes.end()
    }

    fun drawButtonFilled(
        shapes: ShapeRenderer,
        rect: HitRect,
        bg: Color,
        radius: Float = 12f,
    ) {
        drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, radius, bg)
    }

    fun drawSwitchControl(
        shapes: ShapeRenderer,
        rightX: Float,
        centerY: Float,
        checked: Boolean,
        accent: Color = GameUiPalette.ACCENT_PRIMARY,
    ) {
        val trackW = 50f
        val trackH = 28f
        val trackX = rightX - trackW
        val trackY = centerY - trackH * 0.5f
        if (checked) {
            drawRoundedRectFilled(shapes, trackX, trackY, trackW, trackH, trackH * 0.5f, accent)
            shapes.color = GameUiPalette.BG_CANVAS
            shapes.circle(trackX + trackW - 14f, centerY, 10f, 20)
        } else {
            drawRoundedRectFilled(shapes, trackX, trackY, trackW, trackH, trackH * 0.5f, GameUiPalette.BORDER_SUBTLE)
            drawRoundedRectFilled(shapes, trackX + 1.5f, trackY + 1.5f, trackW - 3f, trackH - 3f, (trackH - 3f) * 0.5f, GameUiPalette.SURFACE_ELEVATED)
            shapes.color = GameUiPalette.TEXT_SECONDARY
            shapes.circle(trackX + 14f, centerY, 9f, 20)
        }
    }

    fun drawBackArrowIcon(shapes: ShapeRenderer, centerX: Float, centerY: Float, color: Color) {
        shapes.color = color
        // Shaft
        shapes.rect(centerX - 8f, centerY - 1.5f, 18f, 3f)
        // Arrow head
        shapes.triangle(
            centerX - 10f, centerY,
            centerX - 1f, centerY + 8f,
            centerX - 1f, centerY - 8f,
        )
    }

    fun drawChevronRightIcon(shapes: ShapeRenderer, centerX: Float, centerY: Float, color: Color) {
        shapes.color = color
        shapes.triangle(
            centerX + 5f, centerY,
            centerX - 4f, centerY + 7f,
            centerX - 4f, centerY - 7f,
        )
    }

    fun drawStarIcon(shapes: ShapeRenderer, centerX: Float, centerY: Float, outerRadius: Float, color: Color) {
        shapes.color = color
        val innerRadius = outerRadius * 0.44f
        val step = (Math.PI / 5.0).toFloat()
        val startAngle = (Math.PI / 2.0).toFloat()
        for (i in 0 until 5) {
            val outerAngle = startAngle + i * 2f * step
            val leftInnerAngle = outerAngle - step
            val rightInnerAngle = outerAngle + step
            val ox = centerX + kotlin.math.cos(outerAngle) * outerRadius
            val oy = centerY + kotlin.math.sin(outerAngle) * outerRadius
            val lx = centerX + kotlin.math.cos(leftInnerAngle) * innerRadius
            val ly = centerY + kotlin.math.sin(leftInnerAngle) * innerRadius
            val rx = centerX + kotlin.math.cos(rightInnerAngle) * innerRadius
            val ry = centerY + kotlin.math.sin(rightInnerAngle) * innerRadius
            shapes.triangle(centerX, centerY, lx, ly, ox, oy)
            shapes.triangle(centerX, centerY, ox, oy, rx, ry)
        }
    }

    fun drawPauseBarsIcon(shapes: ShapeRenderer, centerX: Float, centerY: Float, color: Color) {
        shapes.color = color
        shapes.rect(centerX - 7f, centerY - 9f, 5f, 18f)
        shapes.rect(centerX + 2f, centerY - 9f, 5f, 18f)
    }

    fun drawLifeDiamondIcon(shapes: ShapeRenderer, centerX: Float, centerY: Float, radius: Float, filled: Boolean) {
        shapes.color = if (filled) GameUiPalette.ACCENT_DANGER else GameUiPalette.BORDER_SUBTLE
        shapes.triangle(centerX, centerY + radius, centerX - radius, centerY, centerX + radius, centerY)
        shapes.triangle(centerX, centerY - radius, centerX - radius, centerY, centerX + radius, centerY)
    }

    fun drawShieldIcon(shapes: ShapeRenderer, centerX: Float, centerY: Float, color: Color) {
        shapes.color = color
        shapes.rect(centerX - 6f, centerY - 1f, 12f, 8f)
        shapes.triangle(centerX - 6f, centerY - 1f, centerX + 6f, centerY - 1f, centerX, centerY - 8f)
    }

    fun drawBrandEmblem(shapes: ShapeRenderer, centerX: Float, centerY: Float, size: Float) {
        val half = size * 0.5f
        val x = centerX - half
        val y = centerY - half
        drawRoundedRectFilled(shapes, x, y, size, size, size * 0.25f, GameUiPalette.ACCENT_PRIMARY)
        drawRoundedRectFilled(shapes, x + 3f, y + 3f, size - 6f, size - 6f, size * 0.20f, GameUiPalette.BG_CANVAS)
        // Claimed corner slice inside emblem
        drawRoundedRectFilled(shapes, x + 6f, y + 6f, (size - 12f) * 0.52f, size - 12f, 4f, Color(0.055f, 0.455f, 0.565f, 1f))
        // Orb dot
        shapes.color = GameUiPalette.ACCENT_DANGER
        shapes.circle(centerX + size * 0.20f, centerY + size * 0.14f, size * 0.10f, 16)
        // Player dot on border
        shapes.color = GameUiPalette.TEXT_PRIMARY
        shapes.circle(centerX, y + 3f, size * 0.08f, 16)
    }

    fun drawCenteredText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        centerX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale * fontScaleFactor)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, centerX - layout.width * 0.5f, centerY + layout.height * 0.5f)
    }

    fun drawLeftText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        leftX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale * fontScaleFactor)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, leftX, centerY + layout.height * 0.5f)
    }

    fun drawRightText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        rightX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale * fontScaleFactor)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, rightX - layout.width, centerY + layout.height * 0.5f)
    }
}

/**
 * HappyPuppyApps Option A dark-neon UI overlay renderer.
 * Renders Title/Home, Compact Top HUD, Modal Pause, Level Complete, Game Over (with
 * NEW BEST! badge), grouped-card Settings, and dedicated About screens.
 */
class UiOverlayRenderer : Disposable {
    private val glyphLayout = GlyphLayout()
    private val uiLayout = UiLayoutState()
    private val scratchColor = Color()
    private val scratchAccent = Color()
    private val scratchTextPrimary = Color()
    private val scratchTextSecondary = Color()

    private var hasComputedLayout: Boolean = false
    private var lastWorldW: Float = -1f
    private var lastWorldH: Float = -1f
    private var lastSafeTop: Float = -1f
    private var lastSafeBottom: Float = -1f
    private var configuredFont: BitmapFont? = null
    private var happyPuppyLogo: Texture? = null
    private var happyPuppyLogoChecked: Boolean = false

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        layout: BoardLayout,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        route: ScreenRoute,
        sim: ZoneSimulation,
        settings: GameSettings,
        isNewBest: Boolean,
        appVersionName: String,
        appVersionCode: Int,
        sprites: ZoneSprites? = null,
        animClock: Float = 0f,
    ) {
        ensureFontTabularDigits(font)
        ensureLayout(worldW, worldH, safeTop, safeBottom)

        when (route) {
            ScreenRoute.TITLE -> renderTitle(batch, shapes, font, settings, sprites, animClock)
            ScreenRoute.PLAYING -> {
                renderPlayingHud(batch, shapes, font, sim, sprites)
                when (sim.phase) {
                    GamePhase.PAUSED -> renderPauseModal(batch, shapes, font, sim)
                    GamePhase.LEVEL_COMPLETE -> renderLevelCompleteModal(batch, shapes, font, sim)
                    GamePhase.GAME_OVER -> renderGameOverModal(batch, shapes, font, sim, settings, isNewBest)
                    GamePhase.PLAYING, GamePhase.READY -> Unit
                }
            }
            ScreenRoute.SETTINGS -> renderSettings(batch, shapes, font, settings, appVersionName, appVersionCode)
            ScreenRoute.ABOUT -> renderAbout(batch, shapes, font, appVersionName, appVersionCode, sprites)
        }

        // Restore default BitmapFont state for downstream callers.
        font.data.setScale(1f)
        font.color = Color.WHITE
    }

    fun handleTouchDown(
        worldX: Float,
        worldY: Float,
        route: ScreenRoute,
        sim: ZoneSimulation,
    ): UiAction? {
        return routeTouchDown(uiLayout, worldX, worldY, route, sim.phase)
    }

    override fun dispose() {
        happyPuppyLogo?.dispose()
        happyPuppyLogo = null
        happyPuppyLogoChecked = false
    }

    fun renderStartupSplash(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        backdropAlpha: Float,
        contentAlpha: Float,
        contentScale: Float,
        progress: Float,
    ) {
        val bgAlpha = backdropAlpha.coerceIn(0f, 1f)
        val fgAlpha = contentAlpha.coerceIn(0f, 1f)
        if (bgAlpha <= 0.001f && fgAlpha <= 0.001f) return

        ensureFontTabularDigits(font)

        val cx = worldW * 0.5f
        val topEdge = worldH - safeTop - 24f
        val bottomEdge = safeBottom + 24f
        val cy = bottomEdge + (topEdge - bottomEdge) * 0.5f
        val scale = contentScale.coerceIn(0.85f, 1.05f)

        val mascotY = cy + 124f
        val studioTitleY = cy + 16f
        val presentsY = cy - 16f
        val dividerY = cy - 48f
        val emblemY = cy - 108f
        val gameTitleY = cy - 168f
        val taglineY = cy - 202f
        val barW = (worldW * 0.42f).coerceIn(160f, 220f)
        val barH = 4f
        val barY = safeBottom + 78f
        val skipHintY = safeBottom + 48f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Full-screen dark canvas backdrop (stays opaque until foreground clears, then fades cleanly)
        if (bgAlpha > 0.001f) {
            scratchColor.set(GameUiPalette.BG_CANVAS).apply { a = bgAlpha }
            shapes.color = scratchColor
            shapes.rect(0f, 0f, worldW, worldH)
        }

        if (fgAlpha > 0.001f) {
            // Subtle ambient cyan halos behind the studio mascot
            scratchAccent.set(GameUiPalette.ACCENT_PRIMARY).apply { a = 0.06f * fgAlpha }
            shapes.color = scratchAccent
            shapes.circle(cx, mascotY, 128f * scale, 36)
            scratchAccent.a = 0.11f * fgAlpha
            shapes.color = scratchAccent
            shapes.circle(cx, mascotY, 88f * scale, 32)

            // Accent divider pill between studio branding and game identity
            scratchAccent.set(GameUiPalette.ACCENT_PRIMARY).apply { a = 0.72f * fgAlpha }
            GameUiPrimitives.drawRoundedRectFilled(
                shapes = shapes,
                x = cx - 28f,
                y = dividerY - 1.5f,
                w = 56f,
                h = 3f,
                radius = 1.5f,
                color = scratchAccent,
            )

            // Zone Capture neon emblem (matching Title screen)
            val emblemSize = 54f * scale
            val half = emblemSize * 0.5f
            val ex = cx - half
            val ey = emblemY - half
            scratchAccent.set(GameUiPalette.ACCENT_PRIMARY).apply { a = fgAlpha }
            GameUiPrimitives.drawRoundedRectFilled(shapes, ex, ey, emblemSize, emblemSize, emblemSize * 0.25f, scratchAccent)
            scratchColor.set(GameUiPalette.BG_CANVAS).apply { a = fgAlpha }
            GameUiPrimitives.drawRoundedRectFilled(shapes, ex + 3f, ey + 3f, emblemSize - 6f, emblemSize - 6f, emblemSize * 0.20f, scratchColor)
            scratchColor.set(0.055f, 0.455f, 0.565f, fgAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, ex + 6f, ey + 6f, (emblemSize - 12f) * 0.52f, emblemSize - 12f, 4f, scratchColor)
            scratchColor.set(GameUiPalette.ACCENT_DANGER).apply { a = fgAlpha }
            shapes.color = scratchColor
            shapes.circle(cx + emblemSize * 0.20f, emblemY + emblemSize * 0.14f, emblemSize * 0.10f, 16)
            scratchColor.set(GameUiPalette.TEXT_PRIMARY).apply { a = fgAlpha }
            shapes.color = scratchColor
            shapes.circle(cx, ey + 3f, emblemSize * 0.08f, 16)

            // Sleek bottom progress track + fill
            scratchColor.set(GameUiPalette.SURFACE_ELEVATED).apply { a = fgAlpha }
            GameUiPrimitives.drawRoundedRectFilled(
                shapes = shapes,
                x = cx - barW * 0.5f,
                y = barY,
                w = barW,
                h = barH,
                radius = barH * 0.5f,
                color = scratchColor,
            )
            val fillW = (barW * progress.coerceIn(0f, 1f)).coerceAtLeast(if (progress > 0f) barH else 0f)
            if (fillW > 0f) {
                scratchAccent.set(GameUiPalette.ACCENT_PRIMARY).apply { a = fgAlpha }
                GameUiPrimitives.drawRoundedRectFilled(
                    shapes = shapes,
                    x = cx - barW * 0.5f,
                    y = barY,
                    w = fillW,
                    h = barH,
                    radius = barH * 0.5f,
                    color = scratchAccent,
                )
            }
        }
        shapes.end()

        if (fgAlpha <= 0.001f) return

        val logoTexture = loadHappyPuppyLogoIfAvailable()
        scratchTextPrimary.set(GameUiPalette.TEXT_PRIMARY).apply { a = fgAlpha }
        scratchTextSecondary.set(GameUiPalette.TEXT_SECONDARY).apply { a = fgAlpha }

        batch.begin()
        if (logoTexture != null) {
            val aspect = logoTexture.width.toFloat() / logoTexture.height.coerceAtLeast(1).toFloat()
            val drawW = 216f * scale
            val drawH = drawW / aspect
            batch.setColor(1f, 1f, 1f, fgAlpha)
            batch.draw(logoTexture, cx - drawW * 0.5f, mascotY - drawH * 0.5f, drawW, drawH)
            batch.setColor(1f, 1f, 1f, 1f)
        }

        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "HAPPY PUPPY APPS", cx, studioTitleY, 1.55f, scratchTextPrimary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "PRESENTS", cx, presentsY, 0.86f, scratchTextSecondary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "ZONECAPTURE", cx, gameTitleY, 2.10f, scratchTextPrimary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "CARVE TERRITORY. DODGE THE ORBS.", cx, taglineY, 0.90f, scratchTextSecondary,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "TAP ANYWHERE TO SKIP", cx, skipHintY, 0.82f, scratchTextSecondary,
        )
        batch.end()

        font.data.setScale(1f)
        font.color = Color.WHITE
    }

    private fun loadHappyPuppyLogoIfAvailable(): Texture? {
        if (!happyPuppyLogoChecked) {
            happyPuppyLogoChecked = true
            val file = Gdx.files?.internal("images/happy_puppy_logo.png")
            if (file != null && file.exists()) {
                happyPuppyLogo = Texture(file).apply {
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                }
            }
        }
        return happyPuppyLogo
    }

    private fun ensureFontTabularDigits(font: BitmapFont) {
        if (configuredFont !== font) {
            font.setFixedWidthGlyphs("0123456789")
            configuredFont = font
        }
    }

    private fun ensureLayout(worldW: Float, worldH: Float, safeTop: Float, safeBottom: Float) {
        if (!hasComputedLayout ||
            worldW != lastWorldW ||
            worldH != lastWorldH ||
            safeTop != lastSafeTop ||
            safeBottom != lastSafeBottom
        ) {
            uiLayout.recompute(worldW, worldH, safeTop, safeBottom)
            hasComputedLayout = true
            lastWorldW = worldW
            lastWorldH = worldH
            lastSafeTop = safeTop
            lastSafeBottom = safeBottom
        }
    }

    private fun renderTitle(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        settings: GameSettings,
        sprites: ZoneSprites?,
        animClock: Float,
    ) {
        val worldW = uiLayout.worldW
        val worldH = uiLayout.worldH
        val cx = worldW * 0.5f
        val cy = uiLayout.titleCenterY
        val summary = uiLayout.titleSummaryCard
        val diffRect = uiLayout.titleDifficultyRect
        val bgTex = sprites?.backdropFor(SectorTheme.CYBER_GRID)

        if (bgTex != null) {
            batch.begin()
            drawCoverBackdrop(batch, bgTex, worldW, worldH, tint = 0.54f)
            batch.end()
        }

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (bgTex == null) {
            shapes.color = GameUiPalette.BG_CANVAS
            shapes.rect(0f, 0f, worldW, worldH)
        } else {
            shapes.color = SCRIM_TITLE_BACKDROP
            shapes.rect(0f, 0f, worldW, worldH)
        }

        // Hero emblem
        val emblemY = cy + 252f
        GameUiPrimitives.drawBrandEmblem(shapes, cx, emblemY, 64f)

        // High Score & Best Level Summary Card
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            summary,
            16f,
            GameUiPalette.SURFACE_CARD,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        // Center vertical divider inside summary card
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(summary.x + summary.w * 0.5f - 0.75f, summary.y + 16f, 1.5f, summary.h - 32f)

        // Difficulty 3-segment selector pill
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            diffRect,
            12f,
            GameUiPalette.SURFACE_CARD,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        val segPad = 4f
        val segW = (diffRect.w - segPad * 4f) / 3f
        val segH = diffRect.h - segPad * 2f
        val activeIdx = when (settings.difficulty) {
            Difficulty.EASY -> 0
            Difficulty.NORMAL -> 1
            Difficulty.HARD -> 2
        }
        val activeAccent = difficultyAccent(settings.difficulty)
        val activeSegX = diffRect.x + segPad + activeIdx * (segW + segPad)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes,
            activeSegX,
            diffRect.y + segPad,
            segW,
            segH,
            9f,
            activeAccent,
        )

        // Primary PLAY CTA & Secondary buttons
        GameUiPrimitives.drawButtonFilled(shapes, uiLayout.titlePlayRect, GameUiPalette.ACCENT_PRIMARY, 14f)
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            uiLayout.titleSettingsRect,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            uiLayout.titleAboutRect,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        shapes.end()

        batch.begin()
        // Animated 16-bit starfighter & orbiting plasma sentinel around the hero emblem
        val shipIdx = SpriteAnimMath.loopFrame(animClock, 10f, 2)
        val shipTex = sprites?.playerThrustFrames?.getOrNull(shipIdx) ?: sprites?.playerIdle
        if (shipTex != null) {
            val shipSize = 44f
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(
                shipTex,
                cx - shipSize * 0.5f - 6f,
                emblemY - shipSize * 0.5f,
                shipSize * 0.5f,
                shipSize * 0.5f,
                shipSize,
                shipSize,
                1f,
                1f,
                -35f,
                0,
                0,
                shipTex.width,
                shipTex.height,
                false,
                false,
            )
        }
        val orbIdx = SpriteAnimMath.pingPongFrame(animClock, 10f, 3)
        val orbTex = sprites?.orbFrames?.getOrNull(orbIdx)
        if (orbTex != null) {
            val orbAngle = animClock * 1.4f
            val ox = cx + cos(orbAngle) * 44f
            val oy = emblemY + sin(orbAngle) * 20f
            val orbSize = 24f
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(orbTex, ox - orbSize * 0.5f, oy - orbSize * 0.5f, orbSize, orbSize)
        }

        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "ZONECAPTURE", cx, cy + 190f, 2.35f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "CARVE TERRITORY. DODGE THE ORBS.", cx, cy + 150f, 0.98f, GameUiPalette.TEXT_SECONDARY
        )

        val leftColX = summary.x + summary.w * 0.25f
        val rightColX = summary.x + summary.w * 0.75f
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "HIGH SCORE", leftColX, summary.y + summary.h - 24f, 0.85f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "${settings.highScore}", leftColX, summary.y + 30f, 1.55f, GameUiPalette.ACCENT_PRIMARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "BEST LEVEL", rightColX, summary.y + summary.h - 24f, 0.85f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "LVL ${settings.highestLevel}", rightColX, summary.y + 30f, 1.55f, GameUiPalette.ACCENT_SUCCESS
        )

        // Difficulty segments text
        val segCenterY = diffRect.y + diffRect.h * 0.5f
        drawDifficultySegmentLabel(batch, font, "EASY", diffRect.x + segPad + segW * 0.5f, segCenterY, settings.difficulty == Difficulty.EASY)
        drawDifficultySegmentLabel(batch, font, "NORMAL", diffRect.x + segPad * 2f + segW * 1.5f, segCenterY, settings.difficulty == Difficulty.NORMAL)
        drawDifficultySegmentLabel(batch, font, "HARD", diffRect.x + segPad * 3f + segW * 2.5f, segCenterY, settings.difficulty == Difficulty.HARD)

        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            "PLAY",
            uiLayout.titlePlayRect.x + uiLayout.titlePlayRect.w * 0.5f,
            uiLayout.titlePlayRect.y + uiLayout.titlePlayRect.h * 0.5f,
            1.45f,
            GameUiPalette.BG_CANVAS,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            "SETTINGS",
            uiLayout.titleSettingsRect.x + uiLayout.titleSettingsRect.w * 0.5f,
            uiLayout.titleSettingsRect.y + uiLayout.titleSettingsRect.h * 0.5f,
            1.05f,
            GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            "ABOUT",
            uiLayout.titleAboutRect.x + uiLayout.titleAboutRect.w * 0.5f,
            uiLayout.titleAboutRect.y + uiLayout.titleAboutRect.h * 0.5f,
            1.05f,
            GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun drawDifficultySegmentLabel(
        batch: SpriteBatch,
        font: BitmapFont,
        label: String,
        cx: Float,
        cy: Float,
        selected: Boolean,
    ) {
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            label,
            cx,
            cy,
            0.95f,
            if (selected) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_SECONDARY,
        )
    }

    private fun renderPlayingHud(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        sim: ZoneSimulation,
        sprites: ZoneSprites?,
    ) {
        val hud = uiLayout.hudRect
        val pauseBtn = uiLayout.hudPauseRect
        val prog = uiLayout.hudProgressRect
        val worldW = uiLayout.worldW
        val safeTop = uiLayout.safeTop
        val sector = SectorTheme.forLevel(sim.level)
        val sectorAccent = sectorAccentColor(sector)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // HUD fill extending seamlessly into safeTop inset
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(0f, hud.y, worldW, hud.h + safeTop)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(0f, hud.y, worldW, 1.5f)

        // Progress bar track + fill + target marker
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            prog,
            6f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1f,
        )
        val pctFrac = (sim.percentCaptured.toFloat() / 100f).coerceIn(0f, 1f)
        val fillW = (prog.w - 4f) * pctFrac
        val barColor = if (sim.percentCaptured >= sim.targetPercent) {
            GameUiPalette.ACCENT_SUCCESS
        } else {
            sectorAccent
        }
        if (fillW > 2f) {
            GameUiPrimitives.drawRoundedRectFilled(
                shapes,
                prog.x + 2f,
                prog.y + 2f,
                fillW,
                prog.h - 4f,
                4f,
                barColor,
            )
        }
        val targetX = prog.x + 2f + (prog.w - 4f) * (sim.targetPercent.toFloat() / 100f).coerceIn(0f, 1f)
        shapes.color = GameUiPalette.ACCENT_WARN
        shapes.rect(targetX - 1f, prog.y - 2f, 2f, prog.h + 4f)

        // Lives fallback diamonds (only if 16-bit ship sprite is unavailable)
        val maxLivesSlots = maxOf(3, sim.lives).coerceAtMost(5)
        val shipLifeTex = sprites?.playerIdle
        if (shipLifeTex == null) {
            for (i in 0 until maxLivesSlots) {
                GameUiPrimitives.drawLifeDiamondIcon(
                    shapes,
                    centerX = 86f + i * 18f,
                    centerY = hud.y + 22f,
                    radius = 6f,
                    filled = i < sim.lives,
                )
            }
        }

        // Pause button (>= 48x48)
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            pauseBtn,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        GameUiPrimitives.drawPauseBarsIcon(
            shapes,
            pauseBtn.x + pauseBtn.w * 0.5f,
            pauseBtn.y + pauseBtn.h * 0.5f,
            GameUiPalette.TEXT_PRIMARY,
        )
        shapes.end()

        batch.begin()
        if (shipLifeTex != null) {
            val iconSize = 18f
            for (i in 0 until maxLivesSlots) {
                val active = i < sim.lives
                if (active) {
                    batch.setColor(1f, 1f, 1f, 1f)
                } else {
                    batch.setColor(0.35f, 0.42f, 0.55f, 0.38f)
                }
                batch.draw(
                    shipLifeTex,
                    78f + i * 20f,
                    hud.y + 22f - iconSize * 0.5f,
                    iconSize,
                    iconSize,
                )
            }
            batch.setColor(1f, 1f, 1f, 1f)
        }
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "SCORE", 14f, hud.y + 52f, 0.80f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "${sim.score}", 74f, hud.y + 52f, 1.20f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "LVL ${sim.level}", 14f, hud.y + 22f, 0.95f, sectorAccent
        )

        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, sector.displayName, prog.x, hud.y + 50f, 0.78f, sectorAccent
        )
        GameUiPrimitives.drawRightText(
            batch,
            font,
            glyphLayout,
            "${sim.percentCaptured}% / ${sim.targetPercent}%",
            prog.x + prog.w,
            hud.y + 50f,
            1.02f,
            if (sim.percentCaptured >= sim.targetPercent) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_PRIMARY,
        )
        batch.end()
    }

    private fun renderPauseModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        sim: ZoneSimulation,
    ) {
        val card = uiLayout.pauseCard
        GameUiPrimitives.drawModalBackdropAndCard(
            shapes,
            uiLayout.worldW,
            uiLayout.worldH,
            card,
            GameUiPalette.ACCENT_PRIMARY,
        )

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, uiLayout.pauseResumeRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, uiLayout.pauseRestartRect, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, uiLayout.pauseSettingsRect, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, uiLayout.pauseMainMenuRect, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        shapes.end()

        batch.begin()
        val cx = card.x + card.w * 0.5f
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "PAUSED", cx, card.y + card.h - 38f, 1.6f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            "LVL ${sim.level} - SCORE ${sim.score} - ${sim.percentCaptured}%/${sim.targetPercent}%",
            cx,
            card.y + card.h - 68f,
            0.90f,
            GameUiPalette.TEXT_SECONDARY,
        )
        drawButtonText(batch, font, "RESUME", uiLayout.pauseResumeRect, 1.20f, GameUiPalette.BG_CANVAS)
        drawButtonText(batch, font, "RESTART", uiLayout.pauseRestartRect, 1.08f, GameUiPalette.TEXT_PRIMARY)
        drawButtonText(batch, font, "SETTINGS", uiLayout.pauseSettingsRect, 1.08f, GameUiPalette.TEXT_PRIMARY)
        drawButtonText(batch, font, "MAIN MENU", uiLayout.pauseMainMenuRect, 1.08f, GameUiPalette.TEXT_SECONDARY)
        batch.end()
    }

    private fun renderLevelCompleteModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        sim: ZoneSimulation,
    ) {
        val card = uiLayout.levelCompleteCard
        val stats = uiLayout.levelCompleteStatsRect
        GameUiPrimitives.drawModalBackdropAndCard(
            shapes,
            uiLayout.worldW,
            uiLayout.worldH,
            card,
            GameUiPalette.ACCENT_SUCCESS,
        )

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, stats, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        GameUiPrimitives.drawButtonFilled(shapes, uiLayout.levelCompleteNextRect, GameUiPalette.ACCENT_SUCCESS, 12f)
        shapes.end()

        val bonus = if (sim.lastLevelBonus > 0) sim.lastLevelBonus else sim.level * 500
        batch.begin()
        val cx = card.x + card.w * 0.5f
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "LEVEL ${sim.level} CLEARED!", cx, card.y + card.h - 42f, 1.50f, GameUiPalette.ACCENT_SUCCESS
        )
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "CAPTURED", stats.x + 16f, stats.y + stats.h - 24f, 0.95f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawRightText(
            batch, font, glyphLayout, "${sim.percentCaptured}%", stats.x + stats.w - 16f, stats.y + stats.h - 24f, 1.05f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "LEVEL BONUS", stats.x + 16f, stats.y + stats.h * 0.5f, 0.95f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawRightText(
            batch, font, glyphLayout, "+$bonus", stats.x + stats.w - 16f, stats.y + stats.h * 0.5f, 1.15f, GameUiPalette.ACCENT_WARN
        )
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "TOTAL SCORE", stats.x + 16f, stats.y + 24f, 0.95f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawRightText(
            batch, font, glyphLayout, "${sim.score}", stats.x + stats.w - 16f, stats.y + 24f, 1.15f, GameUiPalette.ACCENT_PRIMARY
        )
        drawButtonText(batch, font, "NEXT LEVEL", uiLayout.levelCompleteNextRect, 1.25f, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    private fun renderGameOverModal(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        sim: ZoneSimulation,
        settings: GameSettings,
        isNewBest: Boolean,
    ) {
        val card = uiLayout.gameOverCard
        val stats = uiLayout.gameOverStatsRect
        val border = if (isNewBest) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_DANGER

        GameUiPrimitives.drawModalBackdropAndCard(
            shapes,
            uiLayout.worldW,
            uiLayout.worldH,
            card,
            border,
        )

        val cx = card.x + card.w * 0.5f
        val badgeW = 148f
        val badgeH = 28f
        val badgeY = card.y + card.h - 94f

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (isNewBest) {
            GameUiPrimitives.drawRoundedRectFilled(
                shapes, cx - badgeW * 0.5f, badgeY, badgeW, badgeH, 14f, GameUiPalette.ACCENT_WARN
            )
        }
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, stats, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        GameUiPrimitives.drawButtonFilled(shapes, uiLayout.gameOverPlayAgainRect, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, uiLayout.gameOverMainMenuRect, 12f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        shapes.end()

        val bestScore = maxOf(sim.highScore, settings.highScore, sim.score)
        val bestLevel = maxOf(sim.highestLevel, settings.highestLevel, sim.level)

        batch.begin()
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "GAME OVER", cx, card.y + card.h - 38f, 1.65f, GameUiPalette.ACCENT_DANGER
        )
        if (isNewBest) {
            GameUiPrimitives.drawCenteredText(
                batch, font, glyphLayout, "NEW BEST!", cx, badgeY + badgeH * 0.5f, 0.98f, GameUiPalette.BG_CANVAS
            )
        } else {
            GameUiPrimitives.drawCenteredText(
                batch, font, glyphLayout, "RUN COMPLETE", cx, badgeY + badgeH * 0.5f, 0.92f, GameUiPalette.TEXT_SECONDARY
            )
        }

        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "FINAL SCORE", stats.x + 16f, stats.y + stats.h - 26f, 0.92f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawRightText(
            batch, font, glyphLayout, "${sim.score}", stats.x + stats.w - 16f, stats.y + stats.h - 26f, 1.30f, GameUiPalette.TEXT_PRIMARY
        )

        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "BEST HIGH SCORE", stats.x + 16f, stats.y + stats.h * 0.5f, 0.92f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawRightText(
            batch,
            font,
            glyphLayout,
            "$bestScore",
            stats.x + stats.w - 16f,
            stats.y + stats.h * 0.5f,
            1.18f,
            if (isNewBest) GameUiPalette.ACCENT_WARN else GameUiPalette.ACCENT_PRIMARY,
        )

        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "HIGHEST LEVEL", stats.x + 16f, stats.y + 26f, 0.92f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawRightText(
            batch,
            font,
            glyphLayout,
            "LVL $bestLevel (RUN ${sim.level})",
            stats.x + stats.w - 16f,
            stats.y + 26f,
            0.96f,
            GameUiPalette.ACCENT_SUCCESS,
        )

        drawButtonText(batch, font, "PLAY AGAIN", uiLayout.gameOverPlayAgainRect, 1.20f, GameUiPalette.BG_CANVAS)
        drawButtonText(batch, font, "MAIN MENU", uiLayout.gameOverMainMenuRect, 1.08f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderSettings(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        settings: GameSettings,
        appVersionName: String,
        appVersionCode: Int,
    ) {
        val worldW = uiLayout.worldW
        val worldH = uiLayout.worldH
        val topBar = uiLayout.topBarRect
        val backBtn = uiLayout.subscreenBackRect

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.BG_CANVAS
        shapes.rect(0f, 0f, worldW, worldH)

        // Flat Top AppBar
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(0f, topBar.y, worldW, topBar.h + uiLayout.safeTop)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(0f, topBar.y, worldW, 1.5f)
        GameUiPrimitives.drawBackArrowIcon(
            shapes,
            backBtn.x + backBtn.w * 0.5f,
            backBtn.y + backBtn.h * 0.5f,
            GameUiPalette.TEXT_PRIMARY,
        )

        // Option A Grouped Cards
        drawSettingsCard(shapes, uiLayout.settingsAudioCard, rowCount = 3)
        drawSettingsCard(shapes, uiLayout.settingsGameplayCard, rowCount = 2)
        drawSettingsCard(shapes, uiLayout.settingsA11yCard, rowCount = 1)
        drawSettingsCard(shapes, uiLayout.settingsSupportCard, rowCount = 2)

        // Switches
        GameUiPrimitives.drawSwitchControl(
            shapes,
            uiLayout.settingsSoundRow.x + uiLayout.settingsSoundRow.w - 16f,
            uiLayout.settingsSoundRow.y + uiLayout.settingsSoundRow.h * 0.5f,
            settings.soundEnabled,
        )
        GameUiPrimitives.drawSwitchControl(
            shapes,
            uiLayout.settingsMusicRow.x + uiLayout.settingsMusicRow.w - 16f,
            uiLayout.settingsMusicRow.y + uiLayout.settingsMusicRow.h * 0.5f,
            settings.musicEnabled,
        )
        GameUiPrimitives.drawSwitchControl(
            shapes,
            uiLayout.settingsHapticsRow.x + uiLayout.settingsHapticsRow.w - 16f,
            uiLayout.settingsHapticsRow.y + uiLayout.settingsHapticsRow.h * 0.5f,
            settings.hapticsEnabled,
        )
        GameUiPrimitives.drawSwitchControl(
            shapes,
            uiLayout.settingsReducedMotionRow.x + uiLayout.settingsReducedMotionRow.w - 16f,
            uiLayout.settingsReducedMotionRow.y + uiLayout.settingsReducedMotionRow.h * 0.5f,
            settings.reducedMotion,
        )

        // Difficulty pill badge
        val diffRow = uiLayout.settingsDifficultyRow
        val diffPill = HitRect(diffRow.x + diffRow.w - 112f, diffRow.y + (diffRow.h - 32f) * 0.5f, 96f, 32f)
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, diffPill.x, diffPill.y, diffPill.w, diffPill.h, 16f, difficultyAccent(settings.difficulty)
        )

        // Control Mode segmented toggle pill [ SWIPE | D-PAD ]
        val ctrlRow = uiLayout.settingsControlModeRow
        val ctrlBox = HitRect(ctrlRow.x + ctrlRow.w - 154f, ctrlRow.y + (ctrlRow.h - 34f) * 0.5f, 138f, 34f)
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, ctrlBox, 17f, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 1f
        )
        val halfCtrlW = (ctrlBox.w - 6f) * 0.5f
        val activeCtrlX = if (settings.controlMode == ControlMode.SWIPE) ctrlBox.x + 3f else ctrlBox.x + 3f + halfCtrlW
        GameUiPrimitives.drawRoundedRectFilled(
            shapes, activeCtrlX, ctrlBox.y + 3f, halfCtrlW, ctrlBox.h - 6f, 14f, GameUiPalette.ACCENT_PRIMARY
        )

        // Rate Us star + trailing chevron
        val rateRow = uiLayout.settingsRateRow
        val rateCenterY = rateRow.y + rateRow.h * 0.5f
        GameUiPrimitives.drawStarIcon(
            shapes,
            rateRow.x + rateRow.w - 44f,
            rateCenterY,
            9f,
            GameUiPalette.ACCENT_WARN,
        )
        GameUiPrimitives.drawChevronRightIcon(
            shapes,
            rateRow.x + rateRow.w - 22f,
            rateCenterY,
            GameUiPalette.TEXT_SECONDARY,
        )

        // About trailing chevron
        val aboutRow = uiLayout.settingsAboutRow
        GameUiPrimitives.drawChevronRightIcon(
            shapes,
            aboutRow.x + aboutRow.w - 22f,
            aboutRow.y + aboutRow.h * 0.5f,
            GameUiPalette.TEXT_SECONDARY,
        )

        // Bottom Back button
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            uiLayout.settingsBottomBackRect,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "SETTINGS", backBtn.x + backBtn.w + 8f, topBar.y + topBar.h * 0.5f, 1.40f, GameUiPalette.TEXT_PRIMARY
        )

        // Section Headers
        drawSectionHeader(batch, font, "AUDIO & FEEDBACK", uiLayout.settingsAudioCard.x + 4f, uiLayout.settingsAudioHeaderY)
        drawSectionHeader(batch, font, "GAMEPLAY", uiLayout.settingsGameplayCard.x + 4f, uiLayout.settingsGameplayHeaderY)
        drawSectionHeader(batch, font, "ACCESSIBILITY", uiLayout.settingsA11yCard.x + 4f, uiLayout.settingsA11yHeaderY)
        drawSectionHeader(batch, font, "SUPPORT", uiLayout.settingsSupportCard.x + 4f, uiLayout.settingsSupportHeaderY)

        // Row labels & subtitles
        drawSettingRowText(batch, font, uiLayout.settingsSoundRow, "Sound Effects", "Retro arcade SFX")
        drawSettingRowText(batch, font, uiLayout.settingsMusicRow, "Music", "16-bit chiptune BGM")
        drawSettingRowText(batch, font, uiLayout.settingsHapticsRow, "Haptic Feedback", "Tactile capture & impact")

        drawSettingRowText(batch, font, diffRow, "Difficulty", "Enemy speed & count")
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            settings.difficulty.displayName.uppercase(),
            diffPill.x + diffPill.w * 0.5f,
            diffPill.y + diffPill.h * 0.5f,
            0.90f,
            GameUiPalette.BG_CANVAS,
        )

        drawSettingRowText(
            batch,
            font,
            ctrlRow,
            "Control Mode",
            if (settings.controlMode == ControlMode.SWIPE) "Swipe anywhere" else "Bottom touch pad",
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            "SWIPE",
            ctrlBox.x + 3f + halfCtrlW * 0.5f,
            ctrlBox.y + ctrlBox.h * 0.5f,
            0.80f,
            if (settings.controlMode == ControlMode.SWIPE) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            "D-PAD",
            ctrlBox.x + 3f + halfCtrlW * 1.5f,
            ctrlBox.y + ctrlBox.h * 0.5f,
            0.80f,
            if (settings.controlMode == ControlMode.DPAD) GameUiPalette.BG_CANVAS else GameUiPalette.TEXT_SECONDARY,
        )

        drawSettingRowText(batch, font, uiLayout.settingsReducedMotionRow, "Reduced Motion", "Disable shake & flashes")
        drawSettingRowText(batch, font, rateRow, "Rate Us", "Rate ZoneCapture on Google Play")
        drawSettingRowText(batch, font, aboutRow, "About ZoneCapture", "Version $appVersionName ($appVersionCode)")

        drawButtonText(batch, font, "BACK", uiLayout.settingsBottomBackRect, 1.05f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderAbout(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        appVersionName: String,
        appVersionCode: Int,
        sprites: ZoneSprites?,
    ) {
        val worldW = uiLayout.worldW
        val worldH = uiLayout.worldH
        val cx = worldW * 0.5f
        val topBar = uiLayout.topBarRect
        val backBtn = uiLayout.subscreenBackRect
        val infoCard = uiLayout.aboutInfoCard
        val bgTex = sprites?.backdropFor(SectorTheme.CYBER_GRID)

        if (bgTex != null) {
            batch.begin()
            drawCoverBackdrop(batch, bgTex, worldW, worldH, tint = 0.36f)
            batch.end()
        }

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (bgTex == null) {
            shapes.color = GameUiPalette.BG_CANVAS
            shapes.rect(0f, 0f, worldW, worldH)
        } else {
            shapes.color = SCRIM_ABOUT_BACKDROP
            shapes.rect(0f, 0f, worldW, worldH)
        }

        // Flat Top AppBar
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(0f, topBar.y, worldW, topBar.h + uiLayout.safeTop)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(0f, topBar.y, worldW, 1.5f)
        GameUiPrimitives.drawBackArrowIcon(
            shapes,
            backBtn.x + backBtn.w * 0.5f,
            backBtn.y + backBtn.h * 0.5f,
            GameUiPalette.TEXT_PRIMARY,
        )

        // Hero Emblem (64x64)
        GameUiPrimitives.drawBrandEmblem(shapes, cx, topBar.y - 54f, 64f)

        // Version Pill
        val verPillW = 148f
        val verPillH = 28f
        val verPillY = topBar.y - 156f
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            HitRect(cx - verPillW * 0.5f, verPillY, verPillW, verPillH),
            14f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1f,
        )

        // Trust Pill
        val trustPillW = 290f
        val trustPillH = 30f
        val trustPillY = topBar.y - 236f
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            HitRect(cx - trustPillW * 0.5f, trustPillY, trustPillW, trustPillH),
            15f,
            GameUiPalette.SUCCESS_TINT,
            GameUiPalette.ACCENT_SUCCESS,
            1f,
        )
        GameUiPrimitives.drawShieldIcon(
            shapes,
            cx - trustPillW * 0.5f + 18f,
            trustPillY + trustPillH * 0.5f,
            GameUiPalette.ACCENT_SUCCESS,
        )

        // Info Card (2 rows)
        drawSettingsCard(shapes, infoCard, rowCount = 2)

        // Bottom Back button
        GameUiPrimitives.drawRoundedRectBordered(
            shapes,
            uiLayout.aboutBottomBackRect,
            12f,
            GameUiPalette.SURFACE_ELEVATED,
            GameUiPalette.BORDER_SUBTLE,
            1.5f,
        )
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, "ABOUT", backBtn.x + backBtn.w + 8f, topBar.y + topBar.h * 0.5f, 1.40f, GameUiPalette.TEXT_PRIMARY
        )

        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "ZoneCapture", cx, topBar.y - 108f, 1.75f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "v$appVersionName ($appVersionCode)", cx, verPillY + verPillH * 0.5f, 0.95f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "Neon territory-capture arcade action.", cx, topBar.y - 184f, 0.98f, GameUiPalette.TEXT_SECONDARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "Offline-first - No data collected", cx + 10f, trustPillY + trustPillH * 0.5f, 0.90f, GameUiPalette.ACCENT_SUCCESS
        )

        val row1 = HitRect(infoCard.x, infoCard.y + infoCard.h * 0.5f, infoCard.w, infoCard.h * 0.5f)
        val row2 = HitRect(infoCard.x, infoCard.y, infoCard.w, infoCard.h * 0.5f)
        drawSettingRowText(batch, font, row1, "Controls", "Swipe anywhere or floating D-pad in Settings")
        drawSettingRowText(batch, font, row2, "Arcade Loop", "60 FPS deterministic simulation - Zero tracking")

        drawButtonText(batch, font, "BACK", uiLayout.aboutBottomBackRect, 1.05f, GameUiPalette.TEXT_PRIMARY)

        // HappyPuppyApps Colophon Footer (logo + studio name + copyright at bottom of About)
        val logoTexture = loadHappyPuppyLogoIfAvailable()
        if (logoTexture != null) {
            val logoRect = uiLayout.aboutColophonLogoRect
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(logoTexture, logoRect.x, logoRect.y, logoRect.w, logoRect.h)
        }
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "HappyPuppyApps", cx, uiLayout.safeBottom + 44f, 1.05f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, glyphLayout, "(c) 2026 HappyPuppyApps", cx, uiLayout.safeBottom + 22f, 0.88f, GameUiPalette.TEXT_SECONDARY
        )
        batch.end()
    }

    private fun drawSettingsCard(shapes: ShapeRenderer, card: HitRect, rowCount: Int) {
        GameUiPrimitives.drawRoundedRectBordered(
            shapes, card, 16f, GameUiPalette.SURFACE_CARD, GameUiPalette.BORDER_SUBTLE, 1.5f
        )
        if (rowCount > 1) {
            shapes.color = GameUiPalette.BORDER_SUBTLE
            val step = card.h / rowCount.toFloat()
            for (i in 1 until rowCount) {
                shapes.rect(card.x + 16f, card.y + step * i - 0.5f, card.w - 32f, 1f)
            }
        }
    }

    private fun drawCoverBackdrop(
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

    private fun sectorAccentColor(sector: SectorTheme): Color = when (sector) {
        SectorTheme.CYBER_GRID -> SECTOR_CYBER
        SectorTheme.EMERALD_NEXUS -> SECTOR_EMERALD
        SectorTheme.SOLAR_FORGE -> SECTOR_FORGE
        SectorTheme.NEBULA_CORE -> SECTOR_NEBULA
    }

    companion object {
        private val SCRIM_TITLE_BACKDROP = Color(0.03f, 0.04f, 0.09f, 0.42f)
        private val SCRIM_ABOUT_BACKDROP = Color(0.03f, 0.04f, 0.09f, 0.62f)
        private val SECTOR_CYBER = Color.valueOf("22D3EE")
        private val SECTOR_EMERALD = Color.valueOf("34D399")
        private val SECTOR_FORGE = Color.valueOf("F59E0B")
        private val SECTOR_NEBULA = Color.valueOf("818CF8")
    }

    private fun drawSectionHeader(
        batch: SpriteBatch,
        font: BitmapFont,
        text: String,
        leftX: Float,
        centerY: Float,
    ) {
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, text, leftX, centerY, 0.85f, GameUiPalette.ACCENT_PRIMARY
        )
    }

    private fun drawSettingRowText(
        batch: SpriteBatch,
        font: BitmapFont,
        row: HitRect,
        title: String,
        subtitle: String,
    ) {
        val centerY = row.y + row.h * 0.5f
        val verticalOffset = (row.h * 0.16f).coerceIn(10f, 14f)
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, title, row.x + 16f, centerY + verticalOffset, 1.05f, GameUiPalette.TEXT_PRIMARY
        )
        GameUiPrimitives.drawLeftText(
            batch, font, glyphLayout, subtitle, row.x + 16f, centerY - verticalOffset, 0.82f, GameUiPalette.TEXT_SECONDARY
        )
    }

    private fun drawButtonText(
        batch: SpriteBatch,
        font: BitmapFont,
        label: String,
        rect: HitRect,
        scale: Float,
        color: Color,
    ) {
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            glyphLayout,
            label,
            rect.x + rect.w * 0.5f,
            rect.y + rect.h * 0.5f,
            scale,
            color,
        )
    }

    private fun difficultyAccent(difficulty: Difficulty): Color = when (difficulty) {
        Difficulty.EASY -> GameUiPalette.ACCENT_SUCCESS
        Difficulty.NORMAL -> GameUiPalette.ACCENT_PRIMARY
        Difficulty.HARD -> GameUiPalette.ACCENT_WARN
    }
}
