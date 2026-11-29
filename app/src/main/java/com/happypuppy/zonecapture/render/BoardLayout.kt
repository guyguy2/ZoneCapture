package com.happypuppy.zonecapture.render

import kotlin.math.min

/**
 * Framed playfield bounds in libGDX Y-up virtual world coordinates.
 * Maps top-left core grid coordinates (gx, gy) and continuous positions (vx, vy)
 * to Y-up screen/world coordinates.
 */
data class BoardLayout(
    val originX: Float,
    val originY: Float,
    val cellSize: Float,
    val boardWidth: Float,
    val boardHeight: Float,
    val gridWidth: Int,
    val gridHeight: Int,
) {
    fun cellLeftX(gx: Int): Float = originX + gx * cellSize

    fun cellBottomY(gy: Int): Float = originY + (gridHeight - 1 - gy) * cellSize

    fun cellCenterX(gx: Int): Float = originX + (gx + 0.5f) * cellSize

    fun cellCenterY(gy: Int): Float = originY + (gridHeight - 0.5f - gy) * cellSize

    fun worldX(vx: Float): Float = originX + vx * cellSize

    fun worldY(vy: Float): Float = originY + (gridHeight - vy) * cellSize
}

object BoardLayoutCalculator {
    const val TOP_HUD_HEIGHT = 72f
    const val HUD_BOARD_GAP = 12f
    const val SIDE_PADDING = 12f
    const val BOTTOM_PADDING = 12f

    fun compute(
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        dpadReserve: Float,
        gridW: Int = 40,
        gridH: Int = 60,
    ): BoardLayout {
        val topLimit = worldH - safeTop - TOP_HUD_HEIGHT - HUD_BOARD_GAP
        val bottomLimit = safeBottom + dpadReserve + BOTTOM_PADDING
        val availW = (worldW - SIDE_PADDING * 2f).coerceAtLeast(120f)
        val availH = (topLimit - bottomLimit).coerceAtLeast(180f)

        val cellSize = min(availW / gridW.toFloat(), availH / gridH.toFloat())
        val boardWidth = cellSize * gridW
        val boardHeight = cellSize * gridH
        val originX = (worldW - boardWidth) * 0.5f
        val originY = bottomLimit + (availH - boardHeight) * 0.5f

        return BoardLayout(
            originX = originX,
            originY = originY,
            cellSize = cellSize,
            boardWidth = boardWidth,
            boardHeight = boardHeight,
            gridWidth = gridW,
            gridHeight = gridH,
        )
    }
}
