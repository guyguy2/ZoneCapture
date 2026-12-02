package com.happypuppy.zonecapture.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.utils.Disposable
import java.util.EnumMap

/**
 * Loads and owns all 16-bit sprite textures, sector backdrops, and tileable Pixmaps in assets/sprites/.
 * Gracefully returns null textures/pixmaps if Gdx.files is unavailable (e.g., pure-JVM tests).
 */
class ZoneSprites : Disposable {
    val bgBySector: Map<SectorTheme, Texture?> = EnumMap<SectorTheme, Texture?>(SectorTheme::class.java).apply {
        for (sector in SectorTheme.entries) {
            put(sector, loadTexture(sector.backdropPath, Texture.TextureFilter.Linear))
        }
    }

    val claimedTileBySector: Map<SectorTheme, Pixmap?> = EnumMap<SectorTheme, Pixmap?>(SectorTheme::class.java).apply {
        for (sector in SectorTheme.entries) {
            put(sector, loadPixmap(sector.tilePath))
        }
    }

    val playerIdle: Texture? = loadTexture("sprites/player_idle.png", Texture.TextureFilter.Nearest)
    val playerThrustFrames: Array<Texture?> = arrayOf(
        loadTexture("sprites/player_thrust_1.png", Texture.TextureFilter.Nearest),
        loadTexture("sprites/player_thrust_2.png", Texture.TextureFilter.Nearest),
    )

    val orbFrames: Array<Texture?> = arrayOf(
        loadTexture("sprites/orb_frame_1.png", Texture.TextureFilter.Nearest),
        loadTexture("sprites/orb_frame_2.png", Texture.TextureFilter.Nearest),
        loadTexture("sprites/orb_frame_3.png", Texture.TextureFilter.Nearest),
    )

    val tracerFrames: Array<Texture?> = arrayOf(
        loadTexture("sprites/tracer_frame_1.png", Texture.TextureFilter.Nearest),
        loadTexture("sprites/tracer_frame_2.png", Texture.TextureFilter.Nearest),
    )

    val burstFrames: Array<Texture?> = arrayOf(
        loadTexture("sprites/fx_burst_1.png", Texture.TextureFilter.Nearest),
        loadTexture("sprites/fx_burst_2.png", Texture.TextureFilter.Nearest),
        loadTexture("sprites/fx_burst_3.png", Texture.TextureFilter.Nearest),
    )

    fun backdropFor(sector: SectorTheme): Texture? = bgBySector[sector]

    fun claimedTileFor(sector: SectorTheme): Pixmap? = claimedTileBySector[sector]

    private fun loadTexture(path: String, filter: Texture.TextureFilter): Texture? {
        val files = Gdx.files ?: return null
        val file = files.internal(path)
        if (!file.exists()) return null
        return Texture(file).apply {
            setFilter(filter, filter)
        }
    }

    private fun loadPixmap(path: String): Pixmap? {
        val files = Gdx.files ?: return null
        val file = files.internal(path)
        if (!file.exists()) return null
        return Pixmap(file)
    }

    override fun dispose() {
        for (tex in bgBySector.values) tex?.dispose()
        for (pm in claimedTileBySector.values) pm?.dispose()
        playerIdle?.dispose()
        for (tex in playerThrustFrames) tex?.dispose()
        for (tex in orbFrames) tex?.dispose()
        for (tex in tracerFrames) tex?.dispose()
        for (tex in burstFrames) tex?.dispose()
    }
}
