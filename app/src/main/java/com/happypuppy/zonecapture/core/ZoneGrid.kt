package com.happypuppy.zonecapture.core

/**
 * Flat ByteArray grid with O(1) dirty [version] tracking for cached GPU rendering.
 * Top-left origin: (0, 0) is top-left, (width - 1, height - 1) is bottom-right.
 */
class ZoneGrid(
    val width: Int = DEFAULT_WIDTH,
    val height: Int = DEFAULT_HEIGHT,
) {
    val cells: ByteArray = ByteArray(width * height)
    var version: Long = 0L
        private set

    init {
        require(width >= 3 && height >= 3) { "ZoneGrid dimensions must be at least 3x3" }
        resetToBorderOnly()
        version = 0L
    }

    fun isValid(x: Int, y: Int): Boolean = x in 0 until width && y in 0 until height

    fun isBorderRing(x: Int, y: Int): Boolean =
        x == 0 || x == width - 1 || y == 0 || y == height - 1

    fun get(x: Int, y: Int): CellType {
        if (!isValid(x, y)) return CellType.BORDER
        return CellType.fromId(cells[y * width + x])
    }

    fun getRaw(x: Int, y: Int): Byte {
        if (!isValid(x, y)) return CellType.BORDER.id
        return cells[y * width + x]
    }

    fun set(x: Int, y: Int, type: CellType): Boolean {
        if (!isValid(x, y)) return false
        val idx = y * width + x
        if (cells[idx] == type.id) return false
        cells[idx] = type.id
        version++
        return true
    }

    fun clearTrail(trail: Iterable<GridPoint>) {
        var changed = false
        for (point in trail) {
            if (isValid(point.x, point.y)) {
                val idx = point.y * width + point.x
                if (cells[idx] == CellType.TRAIL.id) {
                    cells[idx] = CellType.UNCLAIMED.id
                    changed = true
                }
            }
        }
        if (changed) {
            version++
        }
    }

    fun isOnBorder(x: Int, y: Int): Boolean {
        val cell = get(x, y)
        return cell == CellType.BORDER || cell == CellType.CLAIMED
    }

    fun fillInterior(type: CellType) {
        var changed = false
        for (y in 1 until height - 1) {
            val rowOffset = y * width
            for (x in 1 until width - 1) {
                if (cells[rowOffset + x] != type.id) {
                    cells[rowOffset + x] = type.id
                    changed = true
                }
            }
        }
        if (changed) {
            version++
        }
    }

    fun resetToBorderOnly() {
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                cells[rowOffset + x] = if (isBorderRing(x, y)) {
                    CellType.BORDER.id
                } else {
                    CellType.UNCLAIMED.id
                }
            }
        }
        version++
    }

    fun countInterior(type: CellType): Int {
        var count = 0
        for (y in 1 until height - 1) {
            val rowOffset = y * width
            for (x in 1 until width - 1) {
                if (cells[rowOffset + x] == type.id) {
                    count++
                }
            }
        }
        return count
    }

    fun copy(): ZoneGrid {
        val clone = ZoneGrid(width, height)
        cells.copyInto(clone.cells)
        clone.version = version
        return clone
    }

    companion object {
        const val DEFAULT_WIDTH = 40
        const val DEFAULT_HEIGHT = 60
    }
}
