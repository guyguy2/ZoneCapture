package com.happypuppy.zonecapture.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StartupSplashControllerTest {

    @Test
    fun progressesThroughFadeInHoldAndGhostFreeTwoStageExit() {
        val splash = StartupSplashController()
        assertTrue(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
        assertEquals(0f, splash.contentAlpha, 0.001f)
        assertEquals(StartupSplashController.MIN_CONTENT_SCALE, splash.contentScale, 0.001f)

        // Advance into fade-in (0.11s): backdrop opaque, content fading in
        stepFrames(splash, totalSeconds = 0.11f, reducedMotion = false)
        assertTrue(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
        assertTrue("Expected partial fade-in alpha, got ${splash.contentAlpha}", splash.contentAlpha in 0.4f..0.6f)
        assertTrue("Expected scale easing up, got ${splash.contentScale}", splash.contentScale > StartupSplashController.MIN_CONTENT_SCALE)

        // Advance into hold (0.60s total)
        stepFrames(splash, totalSeconds = 0.49f, reducedMotion = false)
        assertTrue(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
        assertEquals(1f, splash.contentAlpha, 0.001f)
        assertEquals(1f, splash.contentScale, 0.001f)
        assertTrue("Progress should advance during hold", splash.progress in 0.4f..0.8f)

        // Stage 1 of exit (1.19s total): foreground fades out while backdrop stays opaque
        stepFrames(splash, totalSeconds = 0.59f, reducedMotion = false)
        assertTrue(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
        assertTrue("Expected foreground fading out, got ${splash.contentAlpha}", splash.contentAlpha in 0.2f..0.8f)

        // Stage 2 of exit (1.33s total): foreground is gone, backdrop reveals Title cleanly
        stepFrames(splash, totalSeconds = 0.14f, reducedMotion = false)
        assertTrue(splash.isActive)
        assertTrue(splash.isRevealingUnderlying)
        assertEquals(0f, splash.contentAlpha, 0.001f)
        assertTrue("Expected backdrop fading out, got ${splash.backdropAlpha}", splash.backdropAlpha in 0.2f..0.8f)
        assertEquals(1f, splash.progress, 0.001f)

        // Finish splash (1.50s total)
        stepFrames(splash, totalSeconds = 0.17f, reducedMotion = false)
        assertFalse(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(0f, splash.backdropAlpha, 0.001f)
        assertEquals(0f, splash.contentAlpha, 0.001f)
    }

    @Test
    fun clampsLargeColdStartFrameSpikeSoSplashIsNeverSkippedOnFrameOne() {
        val splash = StartupSplashController()
        splash.step(rawDt = 3.5f, reducedMotion = false)

        assertTrue("Splash must remain active after a single cold-start dt spike", splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
        assertTrue(splash.contentAlpha < 0.35f)
    }

    @Test
    fun skipImmediatelyCompletesSplashAndIsIdempotent() {
        val splash = StartupSplashController()
        splash.step(0.05f, reducedMotion = false)
        assertTrue(splash.isActive)

        assertTrue(splash.skip())
        assertFalse(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(0f, splash.backdropAlpha, 0.001f)
        assertEquals(0f, splash.contentAlpha, 0.001f)
        assertEquals(1f, splash.progress, 0.001f)

        // Subsequent skips return false
        assertFalse(splash.skip())
    }

    @Test
    fun reducedMotionDisablesScaleAndFadeTransitions() {
        val splash = StartupSplashController()
        splash.step(0.02f, reducedMotion = true)

        assertTrue(splash.isActive)
        assertFalse(splash.isRevealingUnderlying)
        assertEquals(1f, splash.backdropAlpha, 0.001f)
        assertEquals(1f, splash.contentAlpha, 0.001f)
        assertEquals(1f, splash.contentScale, 0.001f)

        stepFrames(splash, totalSeconds = 0.95f, reducedMotion = true)
        assertFalse(splash.isActive)
        assertEquals(0f, splash.backdropAlpha, 0.001f)
        assertEquals(0f, splash.contentAlpha, 0.001f)
    }

    @Test
    fun splashThemeResourcesAndBrandAssetsMatchCanvasContract() {
        val appDir = resolveAppDir()
        val colorsXml = File(appDir, "src/main/res/values/colors.xml").readText()
        val stylesXml = File(appDir, "src/main/res/values/styles.xml").readText()
        val manifestXml = File(appDir, "src/main/AndroidManifest.xml").readText()
        val splashIcon = File(appDir, "src/main/res/drawable/ic_splash.xml")
        val splashBranding = File(appDir, "src/main/res/drawable-xxxhdpi/splash_branding_happy_puppy.webp")
        val studioLogo = File(appDir, "src/main/assets/images/happy_puppy_logo.png")

        assertTrue("colors.xml must pin #0B1020", colorsXml.contains("#0B1020", ignoreCase = true))
        assertTrue("styles.xml must define Theme.ZoneCapture.Starting", stylesXml.contains("Theme.ZoneCapture.Starting"))
        assertTrue("styles.xml must inherit Theme.SplashScreen", stylesXml.contains("Theme.SplashScreen"))
        assertTrue("styles.xml must set windowSplashScreenBackground", stylesXml.contains("windowSplashScreenBackground"))
        assertTrue("styles.xml must set windowSplashScreenAnimatedIcon", stylesXml.contains("windowSplashScreenAnimatedIcon"))
        assertTrue("styles.xml must set windowSplashScreenBrandingImage", stylesXml.contains("windowSplashScreenBrandingImage"))
        assertTrue("styles.xml must set postSplashScreenTheme", stylesXml.contains("postSplashScreenTheme"))
        assertTrue("styles.xml must set shortEdges cutout mode", stylesXml.contains("shortEdges"))
        assertTrue("AndroidManifest.xml must apply Theme.ZoneCapture.Starting", manifestXml.contains("@style/Theme.ZoneCapture.Starting"))
        assertTrue("res/drawable/ic_splash.xml must exist", splashIcon.exists())
        assertTrue("res/drawable-xxxhdpi/splash_branding_happy_puppy.webp must exist", splashBranding.exists() && splashBranding.length() > 0L)
        assertTrue("assets/images/happy_puppy_logo.png must exist", studioLogo.exists() && studioLogo.length() > 0L)
    }

    private fun stepFrames(splash: StartupSplashController, totalSeconds: Float, reducedMotion: Boolean) {
        var remaining = totalSeconds
        val dt = 0.02f
        while (remaining > 0.0001f) {
            val stepDt = minOf(dt, remaining)
            splash.step(stepDt, reducedMotion)
            remaining -= stepDt
        }
    }

    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "src/main/res").exists()) cwd else File(cwd, "app")
    }
}
