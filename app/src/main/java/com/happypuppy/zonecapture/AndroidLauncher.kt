package com.happypuppy.zonecapture

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowManager
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var cachedTopInsetPx: Float = 0f

    @Volatile
    private var cachedBottomInsetPx: Float = 0f

    @Volatile
    private var hasAppliedInsets: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = false
        }
        val hapticDriver = AndroidHapticDriver(applicationContext)
        initialize(
            ZoneCaptureGdxGame(
                hapticDriver = hapticDriver,
                safeInsetsPxProvider = { readWindowSafeInsetsPx() },
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                onRateApp = { openPlayStore() },
            ),
            config,
        )

        val decorView = window.decorView
        decorView.setOnApplyWindowInsetsListener { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            cachedTopInsetPx = insets.top.toFloat()
            cachedBottomInsetPx = insets.bottom.toFloat()
            hasAppliedInsets = true
            view.onApplyWindowInsets(windowInsets)
        }
        decorView.requestApplyInsets()
    }

    private fun openPlayStore() {
        runOnUiThread {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(ZoneCaptureGdxGame.playStoreMarketUri(packageName)),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(ZoneCaptureGdxGame.playStoreWebUrl(packageName)),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    startActivity(webIntent)
                } catch (_: ActivityNotFoundException) {
                    // No Play Store or browser installed; ignore safely.
                }
            }
        }
    }

    private fun readWindowSafeInsetsPx(): Pair<Float, Float> {
        if (hasAppliedInsets) {
            return cachedTopInsetPx to cachedBottomInsetPx
        }
        val rootInsets = window?.decorView?.rootWindowInsets ?: return 0f to 0f
        val insets = rootInsets.getInsets(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        )
        return insets.top.toFloat() to insets.bottom.toFloat()
    }
}
