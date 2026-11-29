package com.happypuppy.zonecapture.core

/**
 * 4-neighbor ArrayDeque flood-fill capture and combo scoring over [ZoneGrid].
 */
object ZoneFillAlgorithm {

    data class CaptureResult(
        val capturedCells: List<GridPoint>,
        val trailCells: List<GridPoint>,
        val percentGain: Int,
        val totalPercent: Int,
        val points: Int,
        val comboMultiplier: Float,
        val center: Vec2f,
    )

    fun calculateZonesToCapture(
        grid: ZoneGrid,
        trail: List<GridPoint>,
        enemies: List<EnemyState>,
    ): Set<GridPoint> {
        if (trail.isEmpty()) return emptySet()

        val trailMask = BooleanArray(grid.width * grid.height)
        for (point in trail) {
            if (grid.isValid(point.x, point.y)) {
                trailMask[point.y * grid.width + point.x] = true
            }
        }

        val regions = findUnclaimedRegions(grid, trailMask)
        if (regions.isEmpty()) return emptySet()

        val captured = LinkedHashSet<GridPoint>()
        for (region in regions) {
            if (countEnemiesInRegion(grid.width, region, enemies) == 0) {
                for (idx in region) {
                    captured.add(GridPoint(idx % grid.width, idx / grid.width))
                }
            }
        }
        return captured
    }

    fun performCapture(
        grid: ZoneGrid,
        player: PlayerState,
        enemies: List<EnemyState>,
        previousPercent: Int = calculatePercentCaptured(grid),
    ): CaptureResult? {
        if (player.trail.isEmpty()) return null

        val trailMask = BooleanArray(grid.width * grid.height)
        for (point in player.trail) {
            if (grid.isValid(point.x, point.y)) {
                trailMask[point.y * grid.width + point.x] = true
            }
        }

        val regions = findUnclaimedRegions(grid, trailMask)
        val capturedCells = ArrayList<GridPoint>()
        for (region in regions) {
            if (countEnemiesInRegion(grid.width, region, enemies) == 0) {
                for (idx in region) {
                    val gx = idx % grid.width
                    val gy = idx / grid.width
                    capturedCells.add(GridPoint(gx, gy))
                    grid.set(gx, gy, CellType.CLAIMED)
                }
            }
        }

        val trailCells = player.trail.toList()
        for (point in trailCells) {
            grid.set(point.x, point.y, CellType.CLAIMED)
        }

        val totalCellCount = capturedCells.size + trailCells.size
        val combo = comboMultiplierFor(totalCellCount)
        val points = calculateScore(totalCellCount)
        val totalPercent = calculatePercentCaptured(grid)
        val percentGain = (totalPercent - previousPercent).coerceAtLeast(0)
        val center = computeCenter(capturedCells, trailCells, player.position)

        return CaptureResult(
            capturedCells = capturedCells,
            trailCells = trailCells,
            percentGain = percentGain,
            totalPercent = totalPercent,
            points = points,
            comboMultiplier = combo,
            center = center,
        )
    }

    fun calculatePercentCaptured(grid: ZoneGrid): Int {
        val totalInterior = (grid.width - 2) * (grid.height - 2)
        if (totalInterior <= 0) return 0
        val claimed = grid.countInterior(CellType.CLAIMED)
        return (claimed * 100) / totalInterior
    }

    fun comboMultiplierFor(cellCount: Int): Float = when {
        cellCount > 100 -> 3.0f
        cellCount > 50 -> 2.0f
        cellCount > 20 -> 1.5f
        else -> 1.0f
    }

    fun calculateScore(cellCount: Int): Int {
        val baseScore = cellCount * 10
        val multiplier = comboMultiplierFor(cellCount)
        return (baseScore * multiplier).toInt()
    }

    private fun findUnclaimedRegions(
        grid: ZoneGrid,
        trailMask: BooleanArray,
    ): List<IntArray> {
        val width = grid.width
        val height = grid.height
        val visited = BooleanArray(width * height)
        val regions = ArrayList<IntArray>()
        val queue = ArrayDeque<Int>()
        val unclaimedId = CellType.UNCLAIMED.id

        for (y in 1 until height - 1) {
            val rowOffset = y * width
            for (x in 1 until width - 1) {
                val startIdx = rowOffset + x
                if (visited[startIdx] || trailMask[startIdx] || grid.cells[startIdx] != unclaimedId) {
                    continue
                }

                val region = floodFillRegion(grid, startIdx, trailMask, visited, queue)
                if (region.isNotEmpty()) {
                    regions.add(region)
                }
            }
        }
        return regions
    }

    private fun floodFillRegion(
        grid: ZoneGrid,
        startIdx: Int,
        trailMask: BooleanArray,
        visited: BooleanArray,
        queue: ArrayDeque<Int>,
    ): IntArray {
        val width = grid.width
        val height = grid.height
        val unclaimedId = CellType.UNCLAIMED.id
        val collected = ArrayList<Int>(64)

        queue.clear()
        visited[startIdx] = true
        queue.addLast(startIdx)

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            collected.add(idx)

            val x = idx % width
            val y = idx / width

            if (x - 1 >= 1) {
                val n = idx - 1
                if (!visited[n] && !trailMask[n] && grid.cells[n] == unclaimedId) {
                    visited[n] = true
                    queue.addLast(n)
                }
            }
            if (x + 1 < width - 1) {
                val n = idx + 1
                if (!visited[n] && !trailMask[n] && grid.cells[n] == unclaimedId) {
                    visited[n] = true
                    queue.addLast(n)
                }
            }
            if (y - 1 >= 1) {
                val n = idx - width
                if (!visited[n] && !trailMask[n] && grid.cells[n] == unclaimedId) {
                    visited[n] = true
                    queue.addLast(n)
                }
            }
            if (y + 1 < height - 1) {
                val n = idx + width
                if (!visited[n] && !trailMask[n] && grid.cells[n] == unclaimedId) {
                    visited[n] = true
                    queue.addLast(n)
                }
            }
        }

        return collected.toIntArray()
    }

    private fun countEnemiesInRegion(
        gridWidth: Int,
        regionIndices: IntArray,
        enemies: List<EnemyState>,
    ): Int {
        if (enemies.isEmpty()) return 0
        val regionSet = HashSet<Int>(regionIndices.size * 2)
        for (idx in regionIndices) {
            regionSet.add(idx)
        }

        var count = 0
        for (enemy in enemies) {
            val ex = enemy.position.x.toInt()
            val ey = enemy.position.y.toInt()
            val centerIdx = ey * gridWidth + ex
            val leftIdx = ey * gridWidth + (ex - 1)
            val rightIdx = ey * gridWidth + (ex + 1)
            val upIdx = (ey - 1) * gridWidth + ex
            val downIdx = (ey + 1) * gridWidth + ex

            if (centerIdx in regionSet ||
                leftIdx in regionSet ||
                rightIdx in regionSet ||
                upIdx in regionSet ||
                downIdx in regionSet
            ) {
                count++
            }
        }
        return count
    }

    private fun computeCenter(
        capturedCells: List<GridPoint>,
        trailCells: List<GridPoint>,
        fallback: GridPoint,
    ): Vec2f {
        val source = if (capturedCells.isNotEmpty()) capturedCells else trailCells
        if (source.isEmpty()) {
            return Vec2f(fallback.x + 0.5f, fallback.y + 0.5f)
        }
        var sumX = 0f
        var sumY = 0f
        for (cell in source) {
            sumX += cell.x + 0.5f
            sumY += cell.y + 0.5f
        }
        val count = source.size.toFloat()
        return Vec2f(sumX / count, sumY / count)
    }
}
