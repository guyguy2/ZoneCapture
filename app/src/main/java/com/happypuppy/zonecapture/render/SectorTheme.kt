package com.happypuppy.zonecapture.render

import com.happypuppy.zonecapture.core.Direction
import kotlin.math.abs

/**
 * Pure-Kotlin 16-bit sector visual theme catalog and sprite animation math.
 * Free of libGDX and Android dependencies so it can be unit-tested on the JVM.
 */
enum class SectorTheme(
    val displayName: String,
    val backdropPath: String,
    val tilePath: String,
    val accentHex: String,
    val borderHex: String,
    val highlightHex: String,
    val bevelDarkHex: String,
    val unclaimedRgba: Int,
    val borderRgba: Int,
    val highlightRgba: Int,
    val bevelDarkRgba: Int,
    val accentRimRgba: Int,
) {
    CYBER_GRID(
        displayName = "CYBER GRID",
        backdropPath = "sprites/bg_sector_cyber.png",
        tilePath = "sprites/tile_claimed_cyber.png",
        accentHex = "22D3EE",
        borderHex = "157B9D",
        highlightHex = "67E8F9",
        bevelDarkHex = "083344",
        unclaimedRgba = 0x070B18D6.toInt(),
        borderRgba = 0x157B9DFF.toInt(),
        highlightRgba = 0x67E8F9FF.toInt(),
        bevelDarkRgba = 0x083344FF.toInt(),
        accentRimRgba = 0x22D3EEFF.toInt(),
    ),
    EMERALD_NEXUS(
        displayName = "EMERALD NEXUS",
        backdropPath = "sprites/bg_sector_emerald.png",
        tilePath = "sprites/tile_claimed_emerald.png",
        accentHex = "34D399",
        borderHex = "0F766E",
        highlightHex = "6EE7B7",
        bevelDarkHex = "064E3B",
        unclaimedRgba = 0x061311D6.toInt(),
        borderRgba = 0x0F766EFF.toInt(),
        highlightRgba = 0x6EE7B7FF.toInt(),
        bevelDarkRgba = 0x064E3BFF.toInt(),
        accentRimRgba = 0x34D399FF.toInt(),
    ),
    SOLAR_FORGE(
        displayName = "SOLAR FORGE",
        backdropPath = "sprites/bg_sector_forge.png",
        tilePath = "sprites/tile_claimed_forge.png",
        accentHex = "F59E0B",
        borderHex = "B45309",
        highlightHex = "FDE68A",
        bevelDarkHex = "451A03",
        unclaimedRgba = 0x140D08D6.toInt(),
        borderRgba = 0xB45309FF.toInt(),
        highlightRgba = 0xFDE68AFF.toInt(),
        bevelDarkRgba = 0x451A03FF.toInt(),
        accentRimRgba = 0xF59E0BFF.toInt(),
    ),
    NEBULA_CORE(
        displayName = "NEBULA CORE",
        backdropPath = "sprites/bg_sector_nebula.png",
        tilePath = "sprites/tile_claimed_nebula.png",
        accentHex = "818CF8",
        borderHex = "4338CA",
        highlightHex = "C7D2FE",
        bevelDarkHex = "1E1B4B",
        unclaimedRgba = 0x0A081AD6.toInt(),
        borderRgba = 0x4338CAFF.toInt(),
        highlightRgba = 0xC7D2FEFF.toInt(),
        bevelDarkRgba = 0x1E1B4BFF.toInt(),
        accentRimRgba = 0x818CF8FF.toInt(),
    ),
    ;

    companion object {
        fun forLevel(level: Int): SectorTheme = entries[(level.coerceAtLeast(1) - 1) % entries.size]
    }
}

object SpriteAnimMath {
    fun loopFrame(timeSec: Float, fps: Float, frameCount: Int, phaseOffset: Int = 0): Int {
        if (frameCount <= 1) return 0
        val ticks = (timeSec.coerceAtLeast(0f) * fps.coerceAtLeast(0.001f)).toInt()
        val raw = (ticks + phaseOffset) % frameCount
        return if (raw < 0) raw + frameCount else raw
    }

    fun pingPongFrame(timeSec: Float, fps: Float, frameCount: Int, phaseOffset: Int = 0): Int {
        if (frameCount <= 1) return 0
        if (frameCount == 2) return loopFrame(timeSec, fps, 2, phaseOffset)
        val period = (frameCount - 1) * 2
        val ticks = (timeSec.coerceAtLeast(0f) * fps.coerceAtLeast(0.001f)).toInt()
        var idx = (ticks + phaseOffset) % period
        if (idx < 0) idx += period
        return if (idx < frameCount) idx else period - idx
    }

    fun headingDegreesFor(direction: Direction): Float = when (direction) {
        Direction.UP -> 0f
        Direction.RIGHT -> -90f
        Direction.DOWN -> 180f
        Direction.LEFT -> 90f
        Direction.NONE -> 0f
    }

    fun stepAngleDegrees(currentDeg: Float, targetDeg: Float, maxDeltaDeg: Float): Float {
        var diff = (targetDeg - currentDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        if (abs(diff) <= maxDeltaDeg) return normalizeDegrees(targetDeg)
        val step = if (diff > 0f) maxDeltaDeg else -maxDeltaDeg
        return normalizeDegrees(currentDeg + step)
    }

    private fun normalizeDegrees(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }
}
