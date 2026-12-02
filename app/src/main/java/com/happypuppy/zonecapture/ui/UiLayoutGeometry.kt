package com.happypuppy.zonecapture.ui

import com.happypuppy.zonecapture.core.GamePhase

/**
 * Pure-Kotlin Option A layout geometry for all ZoneCapture screens and modal overlays.
 * Uses libGDX Y-up virtual world coordinates (0 = bottom, worldH = top) and guarantees
 * >= 48 virtual-unit touch targets across all interactive controls.
 */
internal class UiLayoutState {
    var worldW: Float = 540f
    var worldH: Float = 960f
    var safeTop: Float = 0f
    var safeBottom: Float = 0f

    // Title screen
    var titleCardX: Float = 0f
    var titleCardW: Float = 380f
    var titleCenterY: Float = 480f
    var titleSummaryCard = HitRect(0f, 0f, 0f, 0f)
    var titleDifficultyRect = HitRect(0f, 0f, 0f, 0f)
    var titlePlayRect = HitRect(0f, 0f, 0f, 0f)
    var titleSettingsRect = HitRect(0f, 0f, 0f, 0f)
    var titleAboutRect = HitRect(0f, 0f, 0f, 0f)

    // Playing Top HUD
    var hudRect = HitRect(0f, 0f, 0f, 0f)
    var hudPauseRect = HitRect(0f, 0f, 0f, 0f)
    var hudProgressRect = HitRect(0f, 0f, 0f, 0f)

    // Modal Pause
    var pauseCard = HitRect(0f, 0f, 0f, 0f)
    var pauseResumeRect = HitRect(0f, 0f, 0f, 0f)
    var pauseRestartRect = HitRect(0f, 0f, 0f, 0f)
    var pauseSettingsRect = HitRect(0f, 0f, 0f, 0f)
    var pauseMainMenuRect = HitRect(0f, 0f, 0f, 0f)

    // Level Complete Modal
    var levelCompleteCard = HitRect(0f, 0f, 0f, 0f)
    var levelCompleteStatsRect = HitRect(0f, 0f, 0f, 0f)
    var levelCompleteNextRect = HitRect(0f, 0f, 0f, 0f)

    // Game Over Modal
    var gameOverCard = HitRect(0f, 0f, 0f, 0f)
    var gameOverStatsRect = HitRect(0f, 0f, 0f, 0f)
    var gameOverPlayAgainRect = HitRect(0f, 0f, 0f, 0f)
    var gameOverMainMenuRect = HitRect(0f, 0f, 0f, 0f)

    // Shared sub-screen Top Bar
    var topBarRect = HitRect(0f, 0f, 0f, 0f)
    var subscreenBackRect = HitRect(0f, 0f, 0f, 0f)

    // Settings Option A Grouped Cards
    var settingsAudioHeaderY: Float = 0f
    var settingsAudioCard = HitRect(0f, 0f, 0f, 0f)
    var settingsSoundRow = HitRect(0f, 0f, 0f, 0f)
    var settingsMusicRow = HitRect(0f, 0f, 0f, 0f)
    var settingsHapticsRow = HitRect(0f, 0f, 0f, 0f)

    var settingsGameplayHeaderY: Float = 0f
    var settingsGameplayCard = HitRect(0f, 0f, 0f, 0f)
    var settingsDifficultyRow = HitRect(0f, 0f, 0f, 0f)
    var settingsControlModeRow = HitRect(0f, 0f, 0f, 0f)

    var settingsA11yHeaderY: Float = 0f
    var settingsA11yCard = HitRect(0f, 0f, 0f, 0f)
    var settingsReducedMotionRow = HitRect(0f, 0f, 0f, 0f)

    var settingsSupportHeaderY: Float = 0f
    var settingsSupportCard = HitRect(0f, 0f, 0f, 0f)
    var settingsRateRow = HitRect(0f, 0f, 0f, 0f)
    var settingsAboutRow = HitRect(0f, 0f, 0f, 0f)

    var settingsBottomBackRect = HitRect(0f, 0f, 0f, 0f)

    // About screen
    var aboutContainerX: Float = 0f
    var aboutContainerW: Float = 0f
    var aboutInfoCard = HitRect(0f, 0f, 0f, 0f)
    var aboutBottomBackRect = HitRect(0f, 0f, 0f, 0f)
    var aboutColophonLogoRect = HitRect(0f, 0f, 0f, 0f)

    init {
        recompute(540f, 960f, 0f, 0f)
    }

    fun recompute(worldW: Float, worldH: Float, safeTop: Float, safeBottom: Float) {
        this.worldW = worldW.coerceAtLeast(320f)
        this.worldH = worldH.coerceAtLeast(480f)
        this.safeTop = safeTop.coerceAtLeast(0f)
        this.safeBottom = safeBottom.coerceAtLeast(0f)

        recomputeTitle()
        recomputeHud()
        recomputePauseModal()
        recomputeLevelCompleteModal()
        recomputeGameOverModal()
        recomputeSubscreenBar()
        recomputeSettings()
        recomputeAbout()
    }

    private fun recomputeTitle() {
        val contentW = (worldW - 48f).coerceAtMost(420f)
        val contentX = (worldW - contentW) * 0.5f
        val topEdge = worldH - safeTop - 24f
        val bottomEdge = safeBottom + 24f
        val cy = bottomEdge + (topEdge - bottomEdge) * 0.5f

        titleCardX = contentX
        titleCardW = contentW
        titleCenterY = cy

        titleSummaryCard = HitRect(contentX, cy + 28f, contentW, 92f)
        titleDifficultyRect = HitRect(contentX, cy - 42f, contentW, 54f)
        titlePlayRect = HitRect(contentX, cy - 118f, contentW, 60f)

        val halfW = (contentW - 12f) * 0.5f
        titleSettingsRect = HitRect(contentX, cy - 182f, halfW, 52f)
        titleAboutRect = HitRect(contentX + halfW + 12f, cy - 182f, halfW, 52f)
    }

    private fun recomputeHud() {
        val hudY = worldH - safeTop - HUD_HEIGHT
        hudRect = HitRect(0f, hudY, worldW, HUD_HEIGHT)
        hudPauseRect = HitRect(worldW - 12f - 52f, hudY + 10f, 52f, 52f)
        val progX = 204f
        val progW = (worldW - progX - 76f).coerceAtLeast(110f)
        hudProgressRect = HitRect(progX, hudY + 16f, progW, 12f)
    }

    private fun recomputePauseModal() {
        val cardW = (worldW - 56f).coerceAtMost(MODAL_MAX_W)
        val cardH = 362f
        val cardX = (worldW - cardW) * 0.5f
        val cardY = (worldH - cardH) * 0.5f
        pauseCard = HitRect(cardX, cardY, cardW, cardH)

        val btnX = cardX + 24f
        val btnW = cardW - 48f
        pauseMainMenuRect = HitRect(btnX, cardY + 24f, btnW, 50f)
        pauseSettingsRect = HitRect(btnX, cardY + 86f, btnW, 50f)
        pauseRestartRect = HitRect(btnX, cardY + 148f, btnW, 50f)
        pauseResumeRect = HitRect(btnX, cardY + 210f, btnW, 54f)
    }

    private fun recomputeLevelCompleteModal() {
        val cardW = (worldW - 56f).coerceAtMost(MODAL_MAX_W)
        val cardH = 292f
        val cardX = (worldW - cardW) * 0.5f
        val cardY = (worldH - cardH) * 0.5f
        levelCompleteCard = HitRect(cardX, cardY, cardW, cardH)

        val innerX = cardX + 24f
        val innerW = cardW - 48f
        levelCompleteNextRect = HitRect(innerX, cardY + 24f, innerW, 56f)
        levelCompleteStatsRect = HitRect(innerX, cardY + 96f, innerW, 108f)
    }

    private fun recomputeGameOverModal() {
        val cardW = (worldW - 56f).coerceAtMost(MODAL_MAX_W)
        val cardH = 388f
        val cardX = (worldW - cardW) * 0.5f
        val cardY = (worldH - cardH) * 0.5f
        gameOverCard = HitRect(cardX, cardY, cardW, cardH)

        val innerX = cardX + 24f
        val innerW = cardW - 48f
        gameOverMainMenuRect = HitRect(innerX, cardY + 24f, innerW, 50f)
        gameOverPlayAgainRect = HitRect(innerX, cardY + 86f, innerW, 54f)
        gameOverStatsRect = HitRect(innerX, cardY + 156f, innerW, 128f)
    }

    private fun recomputeSubscreenBar() {
        val topBarY = worldH - safeTop - TOP_BAR_HEIGHT
        topBarRect = HitRect(0f, topBarY, worldW, TOP_BAR_HEIGHT)
        subscreenBackRect = HitRect(12f, topBarY + 4f, 52f, 52f)
    }

    private fun recomputeSettings() {
        val marginX = (worldW * 0.036f).coerceIn(16f, 32f)
        val containerW = (worldW - marginX * 2f).coerceAtLeast(280f)
        val containerX = marginX

        val availableH = (topBarRect.y - safeBottom).coerceAtLeast(480f)
        val topPad = (availableH * 0.020f).coerceIn(12f, 28f)
        val bottomPad = (availableH * 0.020f).coerceIn(14f, 28f)
        val backBtnH = (availableH * 0.056f).coerceIn(50f, 64f)
        val backBtnGap = (availableH * 0.022f).coerceIn(12f, 28f)

        val backBtnY = safeBottom + bottomPad
        settingsBottomBackRect = HitRect(containerX, backBtnY, containerW, backBtnH)

        val contentTop = topBarRect.y - topPad
        val contentBottom = backBtnY + backBtnH + backBtnGap
        val usableH = (contentTop - contentBottom).coerceAtLeast(380f)

        val sectionCount = 4
        val sectionGapCount = 3
        val totalRows = 8

        var headerH = (usableH * 0.025f).coerceIn(16f, 24f)
        var headerGap = (usableH * 0.008f).coerceIn(4f, 10f)
        var sectionGap = (usableH * 0.024f).coerceIn(10f, 28f)

        var chromeH = sectionCount * (headerH + headerGap) + sectionGapCount * sectionGap
        var rawRowH = (usableH - chromeH) / totalRows

        // On compact viewports, tighten chrome first so rows always satisfy >= 48u touch target.
        if (rawRowH < MIN_TOUCH_TARGET) {
            headerH = 14f
            headerGap = 3f
            sectionGap = 6f
            chromeH = sectionCount * (headerH + headerGap) + sectionGapCount * sectionGap
            rawRowH = ((usableH - chromeH) / totalRows).coerceAtLeast(MIN_TOUCH_TARGET)
        }

        // Cap extreme row heights on very tall/tablet screens and distribute any surplus into gaps.
        val rowH = rawRowH.coerceAtMost(104f)
        val surplus = (usableH - chromeH - rowH * totalRows).coerceAtLeast(0f)
        if (surplus > 0f) {
            sectionGap += surplus / (sectionGapCount + 1)
        }

        var cursorY = contentTop

        // 1. Audio & Feedback (3 rows: Sound, Music, Haptics)
        settingsAudioHeaderY = cursorY - headerH * 0.5f
        cursorY -= (headerH + headerGap)
        settingsAudioCard = HitRect(containerX, cursorY - rowH * 3f, containerW, rowH * 3f)
        settingsSoundRow = HitRect(containerX, cursorY - rowH, containerW, rowH)
        settingsMusicRow = HitRect(containerX, cursorY - rowH * 2f, containerW, rowH)
        settingsHapticsRow = HitRect(containerX, cursorY - rowH * 3f, containerW, rowH)
        cursorY -= (rowH * 3f + sectionGap)

        // 2. Gameplay (2 rows)
        settingsGameplayHeaderY = cursorY - headerH * 0.5f
        cursorY -= (headerH + headerGap)
        settingsGameplayCard = HitRect(containerX, cursorY - rowH * 2f, containerW, rowH * 2f)
        settingsDifficultyRow = HitRect(containerX, cursorY - rowH, containerW, rowH)
        settingsControlModeRow = HitRect(containerX, cursorY - rowH * 2f, containerW, rowH)
        cursorY -= (rowH * 2f + sectionGap)

        // 3. Accessibility (1 row)
        settingsA11yHeaderY = cursorY - headerH * 0.5f
        cursorY -= (headerH + headerGap)
        settingsA11yCard = HitRect(containerX, cursorY - rowH, containerW, rowH)
        settingsReducedMotionRow = HitRect(containerX, cursorY - rowH, containerW, rowH)
        cursorY -= (rowH + sectionGap)

        // 4. Support (2 rows: Rate Us + About ZoneCapture)
        settingsSupportHeaderY = cursorY - headerH * 0.5f
        cursorY -= (headerH + headerGap)
        settingsSupportCard = HitRect(containerX, cursorY - rowH * 2f, containerW, rowH * 2f)
        settingsRateRow = HitRect(containerX, cursorY - rowH, containerW, rowH)
        settingsAboutRow = HitRect(containerX, cursorY - rowH * 2f, containerW, rowH)
    }

    private fun recomputeAbout() {
        val containerW = (worldW - 32f).coerceAtMost(SETTINGS_MAX_W)
        val containerX = (worldW - containerW) * 0.5f
        aboutContainerX = containerX
        aboutContainerW = containerW

        val cardTop = topBarRect.y - 266f
        val cardH = 128f
        aboutInfoCard = HitRect(containerX, cardTop - cardH, containerW, cardH)

        val backW = containerW.coerceAtMost(220f)
        val backX = (worldW - backW) * 0.5f
        val backY = (aboutInfoCard.y - 74f).coerceAtLeast(safeBottom + 132f)
        aboutBottomBackRect = HitRect(backX, backY, backW, 50f)

        val logoBottomY = safeBottom + 60f
        val availableLogoH = (aboutBottomBackRect.y - 16f - logoBottomY).coerceIn(48f, 92f)
        val logoW = availableLogoH * HAPPY_PUPPY_LOGO_ASPECT
        aboutColophonLogoRect = HitRect(
            x = (worldW - logoW) * 0.5f,
            y = logoBottomY,
            w = logoW,
            h = availableLogoH,
        )
    }

    companion object {
        const val HUD_HEIGHT = 72f
        const val TOP_BAR_HEIGHT = 60f
        const val MODAL_MAX_W = 420f
        const val SETTINGS_MAX_W = 640f
        const val MIN_TOUCH_TARGET = 48f
        const val HAPPY_PUPPY_LOGO_ASPECT = 1.5f
    }
}

internal fun routeTouchDown(
    layout: UiLayoutState,
    worldX: Float,
    worldY: Float,
    route: ScreenRoute,
    phase: GamePhase,
): UiAction? {
    return when (route) {
        ScreenRoute.TITLE -> when {
            layout.titlePlayRect.contains(worldX, worldY) -> UiAction.StartGame
            layout.titleDifficultyRect.contains(worldX, worldY) -> UiAction.CycleDifficulty
            layout.titleSettingsRect.contains(worldX, worldY) -> UiAction.OpenSettings
            layout.titleAboutRect.contains(worldX, worldY) -> UiAction.OpenAbout
            else -> null
        }
        ScreenRoute.SETTINGS -> when {
            layout.subscreenBackRect.contains(worldX, worldY) ||
                layout.settingsBottomBackRect.contains(worldX, worldY) -> UiAction.CloseSettings
            layout.settingsSoundRow.contains(worldX, worldY) -> UiAction.ToggleSound
            layout.settingsMusicRow.contains(worldX, worldY) -> UiAction.ToggleMusic
            layout.settingsHapticsRow.contains(worldX, worldY) -> UiAction.ToggleHaptics
            layout.settingsDifficultyRow.contains(worldX, worldY) -> UiAction.CycleDifficulty
            layout.settingsControlModeRow.contains(worldX, worldY) -> UiAction.ToggleControlMode
            layout.settingsReducedMotionRow.contains(worldX, worldY) -> UiAction.ToggleReducedMotion
            layout.settingsRateRow.contains(worldX, worldY) -> UiAction.RateApp
            layout.settingsAboutRow.contains(worldX, worldY) -> UiAction.OpenAbout
            else -> null
        }
        ScreenRoute.ABOUT -> when {
            layout.subscreenBackRect.contains(worldX, worldY) ||
                layout.aboutBottomBackRect.contains(worldX, worldY) -> UiAction.CloseAbout
            else -> null
        }
        ScreenRoute.PLAYING -> when (phase) {
            GamePhase.PLAYING -> if (layout.hudPauseRect.contains(worldX, worldY)) UiAction.ResumeGame else null
            GamePhase.PAUSED -> when {
                layout.pauseResumeRect.contains(worldX, worldY) -> UiAction.ResumeGame
                layout.pauseRestartRect.contains(worldX, worldY) -> UiAction.RestartGame
                layout.pauseSettingsRect.contains(worldX, worldY) -> UiAction.OpenSettings
                layout.pauseMainMenuRect.contains(worldX, worldY) -> UiAction.BackToTitle
                else -> null
            }
            GamePhase.LEVEL_COMPLETE -> if (layout.levelCompleteNextRect.contains(worldX, worldY)) UiAction.NextLevel else null
            GamePhase.GAME_OVER -> when {
                layout.gameOverPlayAgainRect.contains(worldX, worldY) -> UiAction.RestartGame
                layout.gameOverMainMenuRect.contains(worldX, worldY) -> UiAction.BackToTitle
                else -> null
            }
            GamePhase.READY -> UiAction.StartGame
        }
    }
}

