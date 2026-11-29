package com.happypuppy.zonecapture.core

/**
 * Shared helpers for pure-Kotlin core simulation tests.
 */
internal object TestFixtures {

    fun smallGrid(width: Int = 8, height: Int = 8): ZoneGrid = ZoneGrid(width, height)

    fun playerOnTopBorder(width: Int = 8): PlayerState = PlayerState(
        position = GridPoint(width / 2, 0),
        direction = Direction.NONE,
        isOnBorder = true,
        trail = emptyList(),
    )

    fun ZoneGrid.withCells(vararg cells: Pair<GridPoint, CellType>): ZoneGrid {
        for ((point, cell) in cells) {
            set(point.x, point.y, cell)
        }
        return this
    }
}
