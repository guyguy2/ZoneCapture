package com.happypuppy.zonecapture

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.zonecapture.audio.HapticDriver
import com.happypuppy.zonecapture.audio.NoOpHapticDriver
import com.happypuppy.zonecapture.audio.ZoneAudioController
import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.GamePhase
import com.happypuppy.zonecapture.core.SimEvent
import com.happypuppy.zonecapture.core.ZoneCaptureEngine
import com.happypuppy.zonecapture.core.ZoneSimulation
import com.happypuppy.zonecapture.data.GameRepository
import com.happypuppy.zonecapture.data.GameSettings
import com.happypuppy.zonecapture.data.PreferencesStore
import com.happypuppy.zonecapture.input.GameInputController
import com.happypuppy.zonecapture.render.BoardLayout
import com.happypuppy.zonecapture.render.BoardLayoutCalculator
import com.happypuppy.zonecapture.render.BoardRenderer
import com.happypuppy.zonecapture.render.ZoneSprites
import com.happypuppy.zonecapture.ui.GameUiPalette
import com.happypuppy.zonecapture.ui.GameUiPrimitives
import com.happypuppy.zonecapture.ui.ScreenRoute
import com.happypuppy.zonecapture.ui.StartupSplashController
import com.happypuppy.zonecapture.ui.UiAction
import com.happypuppy.zonecapture.ui.UiOverlayRenderer

class ZoneCaptureGdxGame(
    private val hapticDriver: HapticDriver = NoOpHapticDriver,
    private val safeInsetsPxProvider: () -> Pair<Float, Float> = { 0f to 0f },
    private val appVersionName: String = BuildConfig.VERSION_NAME,
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
    private val simFactory: () -> ZoneSimulation = { ZoneCaptureEngine() },
    private val storeFactory: () -> PreferencesStore = { AndroidPreferencesStore() },
    private val onRateApp: () -> Unit = {},
    private val systemReducedMotionProvider: () -> Boolean = { false },
    private val onFirstFrameRendered: () -> Unit = {},
) : ApplicationAdapter() {

    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont

    private lateinit var sim: ZoneSimulation
    private lateinit var repo: GameRepository
    private lateinit var settings: GameSettings
    private lateinit var sprites: ZoneSprites
    private lateinit var boardRenderer: BoardRenderer
    private lateinit var audio: ZoneAudioController
    private lateinit var inputController: GameInputController
    private lateinit var uiOverlay: UiOverlayRenderer

    private var fontScaleFactor: Float = 1f
    private var uiAnimClock: Float = 0f

    private val navigator = ZoneRouteNavigator()
    private val startupSplash = StartupSplashController()
    private val route: ScreenRoute
        get() = navigator.route
    private var isNewBest: Boolean = false
    private var gameOverRecorded: Boolean = false
    private var lastCatchBackKey: Boolean? = null
    private var systemReducedMotion: Boolean = false
    private var firstFrameNotified: Boolean = false

    private val touchWorld = Vector2()
    private val frameEvents = ArrayList<SimEvent>(16)

    override fun create() {
        camera = OrthographicCamera()
        viewport = ExtendViewport(WORLD_BASE_W, WORLD_BASE_H, camera)
        viewport.apply(true)

        batch = SpriteBatch()
        shapes = ShapeRenderer()
        val fontFile = Gdx.files.internal("fonts/arcade_ui.fnt")
        if (fontFile.exists()) {
            font = BitmapFont(fontFile).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
            fontScaleFactor = 0.40f
        } else {
            font = BitmapFont().apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
            fontScaleFactor = 1f
        }
        GameUiPrimitives.fontScaleFactor = fontScaleFactor

        repo = GameRepository(storeFactory())
        settings = repo.load()
        systemReducedMotion = systemReducedMotionProvider()

        sim = simFactory().apply {
            setHighScoreSummary(settings.highScore, settings.highestLevel)
        }

        sprites = ZoneSprites()
        boardRenderer = BoardRenderer(sprites)
        audio = ZoneAudioController(hapticDriver).apply {
            applySettings(settings)
        }
        inputController = GameInputController(
            onDirection = { dir -> sim.queueDirection(dir) },
        ).apply {
            controlMode = settings.controlMode
        }
        uiOverlay = UiOverlayRenderer()
        syncInputEnabled()
        audio.updateMusic(
            shouldPlay = !startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING,
        )

        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (startupSplash.isActive) {
                    if (startupSplash.skip()) {
                        audio.playUiTap()
                    }
                    return true
                }
                viewport.unproject(touchWorld.set(screenX.toFloat(), screenY.toFloat()))
                val action = uiOverlay.handleTouchDown(touchWorld.x, touchWorld.y, route, sim)
                if (action != null) {
                    audio.playUiTap()
                    handleUiAction(action)
                    return true
                }
                if (route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING) {
                    return inputController.onTouchDown(pointer, touchWorld.x, touchWorld.y)
                }
                // Modal overlays and subscreens swallow all touches underneath.
                return true
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (startupSplash.isActive) return true
                if (route != ScreenRoute.PLAYING || sim.phase != GamePhase.PLAYING) return true
                viewport.unproject(touchWorld.set(screenX.toFloat(), screenY.toFloat()))
                return inputController.onTouchDragged(pointer, touchWorld.x, touchWorld.y)
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (startupSplash.isActive) return true
                val handled = inputController.onTouchUp(pointer)
                return handled || route != ScreenRoute.PLAYING || sim.phase != GamePhase.PLAYING
            }

            override fun keyDown(keycode: Int): Boolean {
                if (startupSplash.isActive &&
                    (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE)
                ) {
                    startupSplash.skip()
                    return true
                }
                if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                    if (route == ScreenRoute.TITLE) {
                        return false
                    }
                    handleBackPressed()
                    return true
                }
                return false
            }
        }
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        val (_, safeBottom) = computeSafeWorldInsets()
        inputController.setLayout(viewport.worldWidth, viewport.worldHeight, safeBottom)
    }

    override fun render() {
        val dt = Gdx.graphics.deltaTime
        val effectiveReducedMotion = settings.reducedMotion || systemReducedMotion
        if (!effectiveReducedMotion) {
            uiAnimClock += dt.coerceIn(0f, 0.05f)
        }
        if (startupSplash.isActive) {
            startupSplash.step(dt, effectiveReducedMotion)
            frameEvents.clear()
        } else if (route == ScreenRoute.PLAYING) {
            sim.stepFrame(dt)
            frameEvents.clear()
            sim.drainEvents(frameEvents)
            if (frameEvents.isNotEmpty()) {
                audio.onEvents(frameEvents)
                for (event in frameEvents) {
                    when (event) {
                        is SimEvent.LifeLost, is SimEvent.LevelCleared -> inputController.reset()
                        is SimEvent.GameOver -> {
                            recordGameOverIfNeeded(event.finalScore, event.levelReached)
                            inputController.reset()
                        }
                        else -> Unit
                    }
                }
            }
            if (sim.phase == GamePhase.GAME_OVER && !gameOverRecorded) {
                recordGameOverIfNeeded(sim.score, sim.level)
                inputController.reset()
            }
        } else {
            frameEvents.clear()
        }

        syncInputEnabled()
        audio.updateMusic(
            shouldPlay = !startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING,
        )

        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val (safeTop, safeBottom) = computeSafeWorldInsets()
        val dpadReserve = if (settings.controlMode == ControlMode.DPAD) {
            DPAD_RESERVE_WORLD
        } else {
            SWIPE_RESERVE_WORLD
        }
        val layout: BoardLayout = BoardLayoutCalculator.compute(
            worldW = worldW,
            worldH = worldH,
            safeTop = safeTop,
            safeBottom = safeBottom,
            dpadReserve = dpadReserve,
            gridW = sim.grid.width,
            gridH = sim.grid.height,
        )
        inputController.setLayout(worldW, worldH, safeBottom, layout.originY)

        Gdx.gl.glClearColor(
            GameUiPalette.BG_CANVAS.r,
            GameUiPalette.BG_CANVAS.g,
            GameUiPalette.BG_CANVAS.b,
            1f,
        )
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        camera.position.set(worldW * 0.5f, worldH * 0.5f, 0f)
        camera.update()
        shapes.projectionMatrix = camera.combined
        batch.projectionMatrix = camera.combined

        if (!startupSplash.isActive || startupSplash.isRevealingUnderlying) {
            if (route == ScreenRoute.PLAYING) {
                boardRenderer.render(
                    batch = batch,
                    shapes = shapes,
                    font = font,
                    layout = layout,
                    sim = sim,
                    events = frameEvents,
                    dt = dt,
                    reducedMotion = effectiveReducedMotion,
                    worldW = worldW,
                    worldH = worldH,
                    fontScaleFactor = fontScaleFactor,
                )

                if (sim.phase == GamePhase.PLAYING) {
                    inputController.drawOverlay(shapes)
                }
            }

            uiOverlay.render(
                batch = batch,
                shapes = shapes,
                font = font,
                layout = layout,
                worldW = worldW,
                worldH = worldH,
                safeTop = safeTop,
                safeBottom = safeBottom,
                route = route,
                sim = sim,
                settings = settings,
                isNewBest = isNewBest,
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                sprites = sprites,
                animClock = uiAnimClock,
            )
        }

        if (startupSplash.isActive) {
            uiOverlay.renderStartupSplash(
                batch = batch,
                shapes = shapes,
                font = font,
                worldW = worldW,
                worldH = worldH,
                safeTop = safeTop,
                safeBottom = safeBottom,
                backdropAlpha = startupSplash.backdropAlpha,
                contentAlpha = startupSplash.contentAlpha,
                contentScale = startupSplash.contentScale,
                progress = startupSplash.progress,
            )
        }

        if (!firstFrameNotified) {
            firstFrameNotified = true
            onFirstFrameRendered()
        }
    }

    override fun pause() {
        if (route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING) {
            sim.pause()
        }
        inputController.reset()
        syncInputEnabled()
        audio.updateMusic(
            shouldPlay = !startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING,
        )
        audio.onPause()
    }

    override fun resume() {
        systemReducedMotion = systemReducedMotionProvider()
        boardRenderer.invalidateTexture()
        inputController.reset()
        syncInputEnabled()
        audio.updateMusic(
            shouldPlay = !startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING,
        )
    }

    override fun dispose() {
        uiOverlay.dispose()
        boardRenderer.dispose()
        sprites.dispose()
        audio.dispose()
        font.dispose()
        shapes.dispose()
        batch.dispose()
    }

    private fun handleBackPressed() {
        when (route) {
            ScreenRoute.SETTINGS -> navigator.closeSettings()
            ScreenRoute.ABOUT -> navigator.closeAbout()
            ScreenRoute.PLAYING -> when (sim.phase) {
                GamePhase.PLAYING -> {
                    sim.pause()
                    inputController.reset()
                }
                GamePhase.PAUSED -> {
                    sim.resume()
                    inputController.reset()
                }
                GamePhase.LEVEL_COMPLETE, GamePhase.GAME_OVER, GamePhase.READY -> {
                    sim.resetToReady()
                    gameOverRecorded = false
                    navigator.goToTitle()
                    inputController.reset()
                }
            }
            ScreenRoute.TITLE -> Unit
        }
        syncInputEnabled()
        audio.updateMusic(
            shouldPlay = !startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING,
        )
    }

    private fun handleUiAction(action: UiAction) {
        when (action) {
            UiAction.StartGame -> {
                isNewBest = false
                gameOverRecorded = false
                boardRenderer.resetEffects()
                sim.startNewGame(settings.difficulty, level = 1)
                navigator.goToPlaying()
                inputController.reset()
            }
            UiAction.ResumeGame -> {
                if (sim.phase == GamePhase.PLAYING) {
                    sim.pause()
                } else {
                    sim.resume()
                }
                inputController.reset()
            }
            UiAction.RestartGame -> {
                isNewBest = false
                gameOverRecorded = false
                boardRenderer.resetEffects()
                sim.startNewGame(settings.difficulty, level = 1)
                navigator.goToPlaying()
                inputController.reset()
            }
            UiAction.NextLevel -> {
                sim.continueNextLevel()
                inputController.reset()
            }
            UiAction.OpenSettings -> {
                navigator.openSettings()
            }
            UiAction.CloseSettings -> {
                navigator.closeSettings()
            }
            UiAction.OpenAbout -> {
                navigator.openAbout()
            }
            UiAction.CloseAbout -> {
                navigator.closeAbout()
            }
            UiAction.BackToTitle -> {
                sim.resetToReady()
                gameOverRecorded = false
                navigator.goToTitle()
                inputController.reset()
            }
            UiAction.ToggleSound -> {
                settings = repo.updateSettings { it.copy(soundEnabled = !it.soundEnabled) }
                audio.applySettings(settings)
            }
            UiAction.ToggleMusic -> {
                settings = repo.updateSettings { it.copy(musicEnabled = !it.musicEnabled) }
                audio.applySettings(settings)
            }
            UiAction.ToggleHaptics -> {
                settings = repo.updateSettings { it.copy(hapticsEnabled = !it.hapticsEnabled) }
                audio.applySettings(settings)
            }
            UiAction.ToggleReducedMotion -> {
                settings = repo.updateSettings { it.copy(reducedMotion = !it.reducedMotion) }
            }
            UiAction.CycleDifficulty -> {
                settings = repo.updateSettings { it.copy(difficulty = it.difficulty.next()) }
            }
            UiAction.ToggleControlMode -> {
                settings = repo.updateSettings { it.copy(controlMode = it.controlMode.toggle()) }
                inputController.controlMode = settings.controlMode
                inputController.reset()
            }
            UiAction.RateApp -> {
                onRateApp()
            }
        }
        syncInputEnabled()
        audio.updateMusic(
            shouldPlay = !startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING,
        )
    }

    private fun syncInputEnabled() {
        inputController.inputEnabled =
            (!startupSplash.isActive && route == ScreenRoute.PLAYING && sim.phase == GamePhase.PLAYING)
        val catchBack = shouldCatchBackKey(route)
        if (lastCatchBackKey != catchBack) {
            Gdx.input?.setCatchKey(Input.Keys.BACK, catchBack)
            lastCatchBackKey = catchBack
        }
    }

    private fun recordGameOverIfNeeded(finalScore: Int, levelReached: Int) {
        if (gameOverRecorded) return
        gameOverRecorded = true
        isNewBest = repo.recordRunResult(finalScore, levelReached)
        settings = repo.load()
        sim.setHighScoreSummary(settings.highScore, settings.highestLevel)
    }

    private fun computeSafeWorldInsets(): Pair<Float, Float> {
        val (providerTopPx, providerBottomPx) = safeInsetsPxProvider()
        val topPx = maxOf(providerTopPx, Gdx.graphics.safeInsetTop.toFloat())
        val bottomPx = maxOf(providerBottomPx, Gdx.graphics.safeInsetBottom.toFloat())
        val screenH = Gdx.graphics.height.coerceAtLeast(1).toFloat()
        val scaleY = viewport.worldHeight / screenH
        return (topPx * scaleY) to (bottomPx * scaleY)
    }

    companion object {
        const val WORLD_BASE_W = 540f
        const val WORLD_BASE_H = 960f
        const val DPAD_RESERVE_WORLD = 168f
        const val SWIPE_RESERVE_WORLD = 20f

        internal fun shouldCatchBackKey(route: ScreenRoute): Boolean = route != ScreenRoute.TITLE

        internal fun playStoreMarketUri(packageName: String): String =
            "market://details?id=$packageName"

        internal fun playStoreWebUrl(packageName: String): String =
            "https://play.google.com/store/apps/details?id=$packageName"
    }
}

internal class ZoneRouteNavigator(
    initialRoute: ScreenRoute = ScreenRoute.TITLE,
) {
    var route: ScreenRoute = initialRoute
        private set
    var previousRouteBeforeSettings: ScreenRoute = ScreenRoute.TITLE
        private set
    var previousRouteBeforeAbout: ScreenRoute = ScreenRoute.TITLE
        private set

    fun shouldCatchBackKey(): Boolean = ZoneCaptureGdxGame.shouldCatchBackKey(route)

    fun goToTitle() {
        route = ScreenRoute.TITLE
    }

    fun goToPlaying() {
        route = ScreenRoute.PLAYING
    }

    fun openSettings() {
        if (route == ScreenRoute.TITLE || route == ScreenRoute.PLAYING) {
            previousRouteBeforeSettings = route
        }
        route = ScreenRoute.SETTINGS
    }

    fun closeSettings() {
        route = previousRouteBeforeSettings
    }

    fun openAbout() {
        if (route != ScreenRoute.ABOUT) {
            previousRouteBeforeAbout = route
        }
        route = ScreenRoute.ABOUT
    }

    fun closeAbout() {
        route = previousRouteBeforeAbout
    }
}
