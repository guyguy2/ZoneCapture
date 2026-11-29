package com.happypuppy.zonecapture.data

import com.happypuppy.zonecapture.core.GamePhase
import com.happypuppy.zonecapture.ui.HitRect
import com.happypuppy.zonecapture.ui.ScreenRoute
import com.happypuppy.zonecapture.ui.UiAction
import com.happypuppy.zonecapture.ui.UiLayoutState
import com.happypuppy.zonecapture.ui.routeTouchDown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLayoutGeometryTest {

    private fun assertMinTouchTarget(label: String, rect: HitRect) {
        assertTrue("$label width ${rect.w} must be >= 48", rect.w >= 48f)
        assertTrue("$label height ${rect.h} must be >= 48", rect.h >= 48f)
    }

    private fun centerOf(rect: HitRect): Pair<Float, Float> =
        (rect.x + rect.w * 0.5f) to (rect.y + rect.h * 0.5f)

    @Test
    fun allInteractiveHitTargetsMeet48UnitFloorAndRespectSafeInsets() {
        val layout = UiLayoutState()
        val safeTop = 54f
        val safeBottom = 38f
        val worldW = 540f
        val worldH = 960f
        layout.recompute(worldW, worldH, safeTop, safeBottom)

        val interactiveRects = listOf(
            "titleDifficultyRect" to layout.titleDifficultyRect,
            "titlePlayRect" to layout.titlePlayRect,
            "titleSettingsRect" to layout.titleSettingsRect,
            "titleAboutRect" to layout.titleAboutRect,
            "hudPauseRect" to layout.hudPauseRect,
            "pauseResumeRect" to layout.pauseResumeRect,
            "pauseRestartRect" to layout.pauseRestartRect,
            "pauseSettingsRect" to layout.pauseSettingsRect,
            "pauseMainMenuRect" to layout.pauseMainMenuRect,
            "levelCompleteNextRect" to layout.levelCompleteNextRect,
            "gameOverPlayAgainRect" to layout.gameOverPlayAgainRect,
            "gameOverMainMenuRect" to layout.gameOverMainMenuRect,
            "subscreenBackRect" to layout.subscreenBackRect,
            "settingsSoundRow" to layout.settingsSoundRow,
            "settingsHapticsRow" to layout.settingsHapticsRow,
            "settingsDifficultyRow" to layout.settingsDifficultyRow,
            "settingsControlModeRow" to layout.settingsControlModeRow,
            "settingsReducedMotionRow" to layout.settingsReducedMotionRow,
            "settingsAboutRow" to layout.settingsAboutRow,
            "settingsBottomBackRect" to layout.settingsBottomBackRect,
            "aboutBottomBackRect" to layout.aboutBottomBackRect,
        )

        for ((name, rect) in interactiveRects) {
            assertMinTouchTarget(name, rect)
            assertTrue("$name top (${rect.y + rect.h}) must clear safeTop", rect.y + rect.h <= worldH - safeTop)
            assertTrue("$name bottom (${rect.y}) must clear safeBottom", rect.y >= safeBottom || name == "settingsBottomBackRect" && rect.y >= safeBottom)
        }
    }

    @Test
    fun routeTouchDownMapsAllScreensAndModalsAccurately() {
        val layout = UiLayoutState().apply { recompute(540f, 960f, 40f, 30f) }

        // Title
        val (playX, playY) = centerOf(layout.titlePlayRect)
        assertEquals(UiAction.StartGame, routeTouchDown(layout, playX, playY, ScreenRoute.TITLE, GamePhase.READY))
        val (diffX, diffY) = centerOf(layout.titleDifficultyRect)
        assertEquals(UiAction.CycleDifficulty, routeTouchDown(layout, diffX, diffY, ScreenRoute.TITLE, GamePhase.READY))
        val (setX, setY) = centerOf(layout.titleSettingsRect)
        assertEquals(UiAction.OpenSettings, routeTouchDown(layout, setX, setY, ScreenRoute.TITLE, GamePhase.READY))
        val (abtX, abtY) = centerOf(layout.titleAboutRect)
        assertEquals(UiAction.OpenAbout, routeTouchDown(layout, abtX, abtY, ScreenRoute.TITLE, GamePhase.READY))

        // Playing HUD
        val (pauseX, pauseY) = centerOf(layout.hudPauseRect)
        assertEquals(UiAction.ResumeGame, routeTouchDown(layout, pauseX, pauseY, ScreenRoute.PLAYING, GamePhase.PLAYING))
        assertNull(routeTouchDown(layout, 270f, 480f, ScreenRoute.PLAYING, GamePhase.PLAYING))

        // Modal Pause (also ensures tapping HUD pause location behind modal doesn't trigger anything)
        val (resX, resY) = centerOf(layout.pauseResumeRect)
        assertEquals(UiAction.ResumeGame, routeTouchDown(layout, resX, resY, ScreenRoute.PLAYING, GamePhase.PAUSED))
        val (rstX, rstY) = centerOf(layout.pauseRestartRect)
        assertEquals(UiAction.RestartGame, routeTouchDown(layout, rstX, rstY, ScreenRoute.PLAYING, GamePhase.PAUSED))
        val (psetX, psetY) = centerOf(layout.pauseSettingsRect)
        assertEquals(UiAction.OpenSettings, routeTouchDown(layout, psetX, psetY, ScreenRoute.PLAYING, GamePhase.PAUSED))
        val (pmenuX, pmenuY) = centerOf(layout.pauseMainMenuRect)
        assertEquals(UiAction.BackToTitle, routeTouchDown(layout, pmenuX, pmenuY, ScreenRoute.PLAYING, GamePhase.PAUSED))
        assertNull(routeTouchDown(layout, pauseX, pauseY, ScreenRoute.PLAYING, GamePhase.PAUSED))

        // Level Complete
        val (nextX, nextY) = centerOf(layout.levelCompleteNextRect)
        assertEquals(UiAction.NextLevel, routeTouchDown(layout, nextX, nextY, ScreenRoute.PLAYING, GamePhase.LEVEL_COMPLETE))

        // Game Over
        val (againX, againY) = centerOf(layout.gameOverPlayAgainRect)
        assertEquals(UiAction.RestartGame, routeTouchDown(layout, againX, againY, ScreenRoute.PLAYING, GamePhase.GAME_OVER))
        val (gmenuX, gmenuY) = centerOf(layout.gameOverMainMenuRect)
        assertEquals(UiAction.BackToTitle, routeTouchDown(layout, gmenuX, gmenuY, ScreenRoute.PLAYING, GamePhase.GAME_OVER))

        // Settings
        val (sndX, sndY) = centerOf(layout.settingsSoundRow)
        assertEquals(UiAction.ToggleSound, routeTouchDown(layout, sndX, sndY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (hapX, hapY) = centerOf(layout.settingsHapticsRow)
        assertEquals(UiAction.ToggleHaptics, routeTouchDown(layout, hapX, hapY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (sdiffX, sdiffY) = centerOf(layout.settingsDifficultyRow)
        assertEquals(UiAction.CycleDifficulty, routeTouchDown(layout, sdiffX, sdiffY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (ctrlX, ctrlY) = centerOf(layout.settingsControlModeRow)
        assertEquals(UiAction.ToggleControlMode, routeTouchDown(layout, ctrlX, ctrlY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (rmX, rmY) = centerOf(layout.settingsReducedMotionRow)
        assertEquals(UiAction.ToggleReducedMotion, routeTouchDown(layout, rmX, rmY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (sabtX, sabtY) = centerOf(layout.settingsAboutRow)
        assertEquals(UiAction.OpenAbout, routeTouchDown(layout, sabtX, sabtY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (sbackX, sbackY) = centerOf(layout.subscreenBackRect)
        assertEquals(UiAction.CloseSettings, routeTouchDown(layout, sbackX, sbackY, ScreenRoute.SETTINGS, GamePhase.READY))
        val (sbbackX, sbbackY) = centerOf(layout.settingsBottomBackRect)
        assertEquals(UiAction.CloseSettings, routeTouchDown(layout, sbbackX, sbbackY, ScreenRoute.SETTINGS, GamePhase.READY))

        // About
        assertEquals(UiAction.CloseAbout, routeTouchDown(layout, sbackX, sbackY, ScreenRoute.ABOUT, GamePhase.READY))
        val (abbackX, abbackY) = centerOf(layout.aboutBottomBackRect)
        assertEquals(UiAction.CloseAbout, routeTouchDown(layout, abbackX, abbackY, ScreenRoute.ABOUT, GamePhase.READY))
    }
}
