package com.happypuppy.zonecapture

import com.happypuppy.zonecapture.core.ControlMode
import com.happypuppy.zonecapture.core.Difficulty
import com.happypuppy.zonecapture.core.Direction
import com.happypuppy.zonecapture.core.GamePhase
import com.happypuppy.zonecapture.core.SimEvent
import com.happypuppy.zonecapture.core.ZoneCaptureEngine
import com.happypuppy.zonecapture.data.GameRepository
import com.happypuppy.zonecapture.data.PreferencesStore
import com.happypuppy.zonecapture.input.GameInputController
import com.happypuppy.zonecapture.render.BoardLayoutCalculator
import com.happypuppy.zonecapture.ui.ScreenRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneCaptureIntegrationTest {

    private class InMemoryPreferencesStore : PreferencesStore {
        private val ints = HashMap<String, Int>()
        private val booleans = HashMap<String, Boolean>()

        override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue

        override fun putInt(key: String, value: Int) {
            ints[key] = value
        }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            booleans[key] ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            booleans[key] = value
        }

        override fun flush() = Unit
    }

    @Test
    fun routeNavigatorReturnsFromAboutToTitleWhenOpenedFromTitle() {
        val nav = ZoneRouteNavigator()
        assertEquals(ScreenRoute.TITLE, nav.route)

        nav.openAbout()
        assertEquals(ScreenRoute.ABOUT, nav.route)

        nav.closeAbout()
        assertEquals(ScreenRoute.TITLE, nav.route)
    }

    @Test
    fun routeNavigatorReturnsFromAboutToSettingsToTitle() {
        val nav = ZoneRouteNavigator()

        nav.openSettings()
        assertEquals(ScreenRoute.SETTINGS, nav.route)

        nav.openAbout()
        assertEquals(ScreenRoute.ABOUT, nav.route)

        nav.closeAbout()
        assertEquals(ScreenRoute.SETTINGS, nav.route)

        nav.closeSettings()
        assertEquals(ScreenRoute.TITLE, nav.route)
    }

    @Test
    fun routeNavigatorReturnsFromSettingsAndAboutBackToPausedPlaying() {
        val nav = ZoneRouteNavigator()
        nav.goToPlaying()
        assertEquals(ScreenRoute.PLAYING, nav.route)

        nav.openSettings()
        assertEquals(ScreenRoute.SETTINGS, nav.route)

        nav.openAbout()
        assertEquals(ScreenRoute.ABOUT, nav.route)

        nav.closeAbout()
        assertEquals(ScreenRoute.SETTINGS, nav.route)

        nav.closeSettings()
        assertEquals(ScreenRoute.PLAYING, nav.route)
    }

    @Test
    fun routeNavigatorShouldCatchBackKeyOnlyOffTitleScreen() {
        assertFalse(ZoneCaptureGdxGame.shouldCatchBackKey(ScreenRoute.TITLE))
        assertTrue(ZoneCaptureGdxGame.shouldCatchBackKey(ScreenRoute.PLAYING))
        assertTrue(ZoneCaptureGdxGame.shouldCatchBackKey(ScreenRoute.SETTINGS))
        assertTrue(ZoneCaptureGdxGame.shouldCatchBackKey(ScreenRoute.ABOUT))

        val nav = ZoneRouteNavigator()
        assertFalse(nav.shouldCatchBackKey())

        nav.openSettings()
        assertTrue(nav.shouldCatchBackKey())

        nav.openAbout()
        assertTrue(nav.shouldCatchBackKey())

        nav.closeAbout()
        assertTrue(nav.shouldCatchBackKey())

        nav.closeSettings()
        assertFalse(nav.shouldCatchBackKey())

        nav.goToPlaying()
        assertTrue(nav.shouldCatchBackKey())

        nav.goToTitle()
        assertFalse(nav.shouldCatchBackKey())
    }

    @Test
    fun dpadReservePreventsBoardOverlapAcrossPortraitSizesAndSafeInsets() {
        val configs = listOf(
            Triple(540f, 960f, 0f to 0f),
            Triple(540f, 1200f, 48f to 32f),
            Triple(540f, 840f, 36f to 24f),
        )
        val input = GameInputController(onDirection = {}, densityProvider = { 2f })
        input.controlMode = ControlMode.DPAD

        for ((worldW, worldH, insets) in configs) {
            val (safeTop, safeBottom) = insets
            input.setLayout(worldW, worldH, safeBottom)
            val (_, dpadCenterY) = input.dpadCenter()
            val dpadTopEdge = dpadCenterY + input.dpadRadius()

            val dpadLayout = BoardLayoutCalculator.compute(
                worldW = worldW,
                worldH = worldH,
                safeTop = safeTop,
                safeBottom = safeBottom,
                dpadReserve = ZoneCaptureGdxGame.DPAD_RESERVE_WORLD,
            )
            assertTrue(
                "Board bottom (${dpadLayout.originY}) must clear D-pad top ($dpadTopEdge) at ${worldW}x${worldH}",
                dpadLayout.originY > dpadTopEdge,
            )

            val swipeLayout = BoardLayoutCalculator.compute(
                worldW = worldW,
                worldH = worldH,
                safeTop = safeTop,
                safeBottom = safeBottom,
                dpadReserve = ZoneCaptureGdxGame.SWIPE_RESERVE_WORLD,
            )
            assertTrue(swipeLayout.originY >= safeBottom + ZoneCaptureGdxGame.SWIPE_RESERVE_WORLD)
            assertTrue(
                swipeLayout.originY + swipeLayout.boardHeight <=
                    worldH - safeTop - BoardLayoutCalculator.TOP_HUD_HEIGHT - BoardLayoutCalculator.HUD_BOARD_GAP + 0.01f
            )
        }
    }

    private fun stepCells(sim: ZoneCaptureEngine, count: Int) {
        var moved = 0
        var ticks = 0
        var lastPos = sim.player.position
        val startLives = sim.lives
        while (moved < count && sim.phase == GamePhase.PLAYING && sim.lives == startLives && ticks < count * 10) {
            sim.stepFixed()
            ticks++
            if (sim.player.position != lastPos) {
                lastPos = sim.player.position
                moved++
            }
        }
    }

    @Test
    fun engineGameOverUpdatesRepositoryAndHighScoreSummary() {
        val repo = GameRepository(InMemoryPreferencesStore())
        val initialSettings = repo.load()
        val sim = ZoneCaptureEngine()
        sim.setHighScoreSummary(initialSettings.highScore, initialSettings.highestLevel)
        sim.startNewGame(Difficulty.NORMAL, level = 1)

        // Carve a small rectangle to score points before losing lives on self-trail.
        sim.queueDirection(Direction.DOWN)
        stepCells(sim, 3)
        sim.queueDirection(Direction.RIGHT)
        stepCells(sim, 3)
        sim.queueDirection(Direction.UP)
        stepCells(sim, 3)

        assertTrue(sim.score > 0)

        // Trigger 3 self-trail collisions in unclaimed space (y >= 4) to enter GAME_OVER.
        var safety = 0
        while (sim.phase != GamePhase.GAME_OVER && safety < 5) {
            safety++
            sim.queueDirection(Direction.DOWN)
            stepCells(sim, 7)
            sim.queueDirection(Direction.RIGHT)
            stepCells(sim, 2)
            sim.queueDirection(Direction.UP)
            stepCells(sim, 2)
            sim.queueDirection(Direction.LEFT)
            stepCells(sim, 2)
        }
        assertEquals(GamePhase.GAME_OVER, sim.phase)

        val events = ArrayList<SimEvent>()
        sim.drainEvents(events)
        val gameOver = events.filterIsInstance<SimEvent.GameOver>().single()

        val isNewBest = repo.recordRunResult(gameOver.finalScore, gameOver.levelReached)
        assertTrue(isNewBest)

        val updated = repo.load()
        sim.setHighScoreSummary(updated.highScore, updated.highestLevel)
        assertEquals(gameOver.finalScore, updated.highScore)
        assertEquals(gameOver.finalScore, sim.highScore)
        assertEquals(gameOver.levelReached, updated.highestLevel)
        assertEquals(gameOver.levelReached, sim.highestLevel)
    }

    @Test
    fun playStoreLinksUseExpectedPackageFormat() {
        assertEquals(
            "market://details?id=com.happypuppy.zonecapture",
            ZoneCaptureGdxGame.playStoreMarketUri("com.happypuppy.zonecapture"),
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.happypuppy.zonecapture",
            ZoneCaptureGdxGame.playStoreWebUrl("com.happypuppy.zonecapture"),
        )
    }
}
