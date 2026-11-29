package com.happypuppy.zonecapture.core

/**
 * Pure-Kotlin player movement transitions, reverse-direction guard, and 2-slot turn-input queue.
 */
object PlayerController {

    data class MoveOutcome(
        val player: PlayerState,
        val trailStarted: Boolean = false,
        val returnedToBorder: Boolean = false,
    )

    fun moveInDirection(
        grid: ZoneGrid,
        player: PlayerState,
        direction: Direction,
    ): MoveOutcome {
        if (direction == Direction.NONE) {
            return MoveOutcome(player)
        }

        val newPos = GridPoint(player.position.x + direction.dx, player.position.y + direction.dy)
        if (!grid.isValid(newPos.x, newPos.y)) {
            return MoveOutcome(player)
        }

        val wasOnBorder = player.isOnBorder
        val targetCell = grid.get(newPos.x, newPos.y)
        val isNowOnBorder = targetCell == CellType.CLAIMED || targetCell == CellType.BORDER

        return when {
            // 1. Border -> Unclaimed: start a new trail
            wasOnBorder && targetCell == CellType.UNCLAIMED -> {
                grid.set(newPos.x, newPos.y, CellType.TRAIL)
                MoveOutcome(
                    player = player.copy(
                        position = newPos,
                        direction = direction,
                        isOnBorder = false,
                        trail = listOf(newPos),
                    ),
                    trailStarted = true,
                )
            }

            // 2. Unclaimed -> Unclaimed: continue active trail
            !wasOnBorder && targetCell == CellType.UNCLAIMED -> {
                grid.set(newPos.x, newPos.y, CellType.TRAIL)
                MoveOutcome(
                    player = player.copy(
                        position = newPos,
                        direction = direction,
                        isOnBorder = false,
                        trail = player.trail + newPos,
                    ),
                )
            }

            // 3. Unclaimed -> Claimed/Border: return to safe territory
            !wasOnBorder && isNowOnBorder -> {
                MoveOutcome(
                    player = player.copy(
                        position = newPos,
                        direction = direction,
                        isOnBorder = true,
                    ),
                    returnedToBorder = player.trail.isNotEmpty(),
                )
            }

            // 4. Border/Claimed -> Border/Claimed: patrol along safe edge
            wasOnBorder && isNowOnBorder -> {
                MoveOutcome(
                    player = player.copy(
                        position = newPos,
                        direction = direction,
                        isOnBorder = true,
                    ),
                )
            }

            // 5. Stepping onto own TRAIL cell: move without appending; CollisionDetection handles death
            targetCell == CellType.TRAIL -> {
                MoveOutcome(
                    player = player.copy(
                        position = newPos,
                        direction = direction,
                    ),
                )
            }

            else -> MoveOutcome(player)
        }
    }

    fun setDirection(player: PlayerState, direction: Direction): PlayerState {
        if (!isDirectionAllowed(player.isOnBorder, player.direction, direction)) {
            return player
        }
        return player.copy(direction = direction)
    }

    fun isDirectionAllowed(
        isOnBorder: Boolean,
        currentDirection: Direction,
        requestedDirection: Direction,
    ): Boolean {
        if (!isOnBorder &&
            currentDirection != Direction.NONE &&
            requestedDirection == currentDirection.opposite()
        ) {
            return false
        }
        return true
    }

    fun resetPlayer(gridWidth: Int): PlayerState = PlayerState(
        position = GridPoint(gridWidth / 2, 0),
        direction = Direction.NONE,
        isOnBorder = true,
        trail = emptyList(),
    )

    fun hasCompletedTrail(player: PlayerState): Boolean =
        player.trail.isNotEmpty() && player.isOnBorder
}

/**
 * 2-slot orthogonal turn-input queue so rapid multi-turn swipe sequences
 * (e.g., RIGHT -> DOWN or UP -> LEFT) never drop between fixed-timestep cell steps.
 */
class TurnInputBuffer(private val capacity: Int = 2) {
    private val queue = ArrayDeque<Direction>(capacity)
    var turnAppliedThisStep: Boolean = false
        private set

    val size: Int
        get() = queue.size

    fun enqueue(
        player: PlayerState,
        requested: Direction,
    ): Direction? {
        if (requested == Direction.NONE) return null

        if (player.direction == Direction.NONE || !turnAppliedThisStep) {
            if (requested == player.direction) return null
            if (!PlayerController.isDirectionAllowed(player.isOnBorder, player.direction, requested)) {
                return null
            }
            turnAppliedThisStep = true
            return requested
        }

        val lastEffective = if (queue.isEmpty()) player.direction else queue.last()
        if (requested == lastEffective) return null
        if (queue.size >= capacity) return null
        if (!PlayerController.isDirectionAllowed(player.isOnBorder, lastEffective, requested)) {
            return null
        }
        queue.addLast(requested)
        return null
    }

    fun consumeAfterStep(player: PlayerState): Direction? {
        turnAppliedThisStep = false
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (next != player.direction &&
                PlayerController.isDirectionAllowed(player.isOnBorder, player.direction, next)
            ) {
                turnAppliedThisStep = true
                return next
            }
        }
        return null
    }

    fun clear() {
        queue.clear()
        turnAppliedThisStep = false
    }
}
