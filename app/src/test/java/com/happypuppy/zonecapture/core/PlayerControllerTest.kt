package com.happypuppy.zonecapture.core

import com.happypuppy.zonecapture.core.TestFixtures.withCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControllerTest {

    private fun playerOnTopBorder(): PlayerState =
        PlayerState(
            position = GridPoint(4, 0),
            direction = Direction.NONE,
            isOnBorder = true,
            trail = emptyList(),
        )

    @Test
    fun moveInDirection_noneReturnsSamePlayer() {
        val grid = TestFixtures.smallGrid()
        val player = playerOnTopBorder()

        val outcome = PlayerController.moveInDirection(grid, player, Direction.NONE)

        assertSame(player, outcome.player)
        assertFalse(outcome.trailStarted)
    }

    @Test
    fun moveInDirection_outOfBoundsReturnsSamePlayer() {
        val grid = TestFixtures.smallGrid()
        val player = playerOnTopBorder().copy(position = GridPoint(0, 0))

        val outcome = PlayerController.moveInDirection(grid, player, Direction.LEFT)

        assertSame(player, outcome.player)
    }

    @Test
    fun moveInDirection_fromBorderIntoUnclaimedStartsTrail() {
        val grid = TestFixtures.smallGrid()
        val player = playerOnTopBorder()

        val outcome = PlayerController.moveInDirection(grid, player, Direction.DOWN)

        val newPos = GridPoint(4, 1)
        assertTrue(outcome.trailStarted)
        assertEquals(newPos, outcome.player.position)
        assertEquals(Direction.DOWN, outcome.player.direction)
        assertFalse(outcome.player.isOnBorder)
        assertEquals(listOf(newPos), outcome.player.trail)
        assertEquals(CellType.TRAIL, grid.get(newPos.x, newPos.y))
    }

    @Test
    fun moveInDirection_continuesTrailInUnclaimed() {
        val startPos = GridPoint(4, 1)
        val grid = TestFixtures.smallGrid().withCells(startPos to CellType.TRAIL)
        val player = playerOnTopBorder().copy(
            position = startPos,
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(startPos),
        )

        val outcome = PlayerController.moveInDirection(grid, player, Direction.DOWN)

        val newPos = GridPoint(4, 2)
        assertFalse(outcome.trailStarted)
        assertEquals(newPos, outcome.player.position)
        assertFalse(outcome.player.isOnBorder)
        assertEquals(listOf(startPos, newPos), outcome.player.trail)
        assertEquals(CellType.TRAIL, grid.get(newPos.x, newPos.y))
        assertEquals(CellType.TRAIL, grid.get(startPos.x, startPos.y))
    }

    @Test
    fun moveInDirection_returnToBorderFromUnclaimedKeepsTrailButSetsOnBorder() {
        val trail = (1..6).map { y -> GridPoint(4, y) }
        val grid = TestFixtures.smallGrid().withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = playerOnTopBorder().copy(
            position = GridPoint(4, 6),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = trail,
        )

        val outcome = PlayerController.moveInDirection(grid, player, Direction.DOWN)

        val newPos = GridPoint(4, 7)
        assertTrue(outcome.returnedToBorder)
        assertEquals(newPos, outcome.player.position)
        assertTrue(outcome.player.isOnBorder)
        assertEquals(trail, outcome.player.trail)
        assertEquals(CellType.BORDER, grid.get(newPos.x, newPos.y))
    }

    @Test
    fun moveInDirection_alongBorderStaysOnBorderAndDoesNotMarkTrail() {
        val grid = TestFixtures.smallGrid()
        val player = playerOnTopBorder()

        val outcome = PlayerController.moveInDirection(grid, player, Direction.RIGHT)

        val newPos = GridPoint(5, 0)
        assertEquals(newPos, outcome.player.position)
        assertTrue(outcome.player.isOnBorder)
        assertTrue(outcome.player.trail.isEmpty())
        assertEquals(CellType.BORDER, grid.get(newPos.x, newPos.y))
    }

    @Test
    fun moveInDirection_intoOwnTrailMovesPlayerWithoutChangingCell() {
        val trailCell = GridPoint(4, 2)
        val playerPos = GridPoint(5, 2)
        val trail = listOf(GridPoint(4, 1), trailCell, GridPoint(5, 1), playerPos)
        val grid = TestFixtures.smallGrid().withCells(*trail.map { it to CellType.TRAIL }.toTypedArray())
        val player = playerOnTopBorder().copy(
            position = playerPos,
            direction = Direction.LEFT,
            isOnBorder = false,
            trail = trail,
        )

        val outcome = PlayerController.moveInDirection(grid, player, Direction.LEFT)

        assertEquals(trailCell, outcome.player.position)
        assertEquals(Direction.LEFT, outcome.player.direction)
        assertEquals(CellType.TRAIL, grid.get(trailCell.x, trailCell.y))
        assertEquals(trail, outcome.player.trail)
    }

    @Test
    fun setDirection_updatesDirectionOnBorder() {
        val player = playerOnTopBorder()

        val result = PlayerController.setDirection(player, Direction.RIGHT)

        assertEquals(Direction.RIGHT, result.direction)
        assertEquals(player.position, result.position)
    }

    @Test
    fun setDirection_blocksReverseWhileDrawingTrail() {
        val player = playerOnTopBorder().copy(
            position = GridPoint(4, 2),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(GridPoint(4, 1), GridPoint(4, 2)),
        )

        val result = PlayerController.setDirection(player, Direction.UP)

        assertEquals(Direction.DOWN, result.direction)
        assertSame(player, result)
    }

    @Test
    fun setDirection_allowsReverseWhenOnBorder() {
        val player = playerOnTopBorder().copy(
            direction = Direction.RIGHT,
            isOnBorder = true,
        )

        val result = PlayerController.setDirection(player, Direction.LEFT)

        assertEquals(Direction.LEFT, result.direction)
    }

    @Test
    fun setDirection_allowsPerpendicularTurnWhileDrawingTrail() {
        val player = playerOnTopBorder().copy(
            position = GridPoint(4, 2),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(GridPoint(4, 1), GridPoint(4, 2)),
        )

        val result = PlayerController.setDirection(player, Direction.RIGHT)

        assertEquals(Direction.RIGHT, result.direction)
        assertNotEquals(player.direction, result.direction)
    }

    @Test
    fun resetPlayer_placesPlayerOnTopBorderCenter() {
        val result = PlayerController.resetPlayer(gridWidth = 10)

        assertEquals(GridPoint(5, 0), result.position)
        assertEquals(Direction.NONE, result.direction)
        assertTrue(result.isOnBorder)
        assertTrue(result.trail.isEmpty())
    }

    @Test
    fun hasCompletedTrail_trueWhenTrailNonEmptyAndOnBorder() {
        val player = playerOnTopBorder().copy(
            trail = listOf(GridPoint(4, 1), GridPoint(4, 2)),
            isOnBorder = true,
        )
        assertTrue(PlayerController.hasCompletedTrail(player))
    }

    @Test
    fun hasCompletedTrail_falseWhenTrailEmpty() {
        val player = playerOnTopBorder().copy(trail = emptyList(), isOnBorder = true)
        assertFalse(PlayerController.hasCompletedTrail(player))
    }

    @Test
    fun hasCompletedTrail_falseWhenStillDrawingTrail() {
        val player = playerOnTopBorder().copy(
            trail = listOf(GridPoint(4, 1)),
            isOnBorder = false,
        )
        assertFalse(PlayerController.hasCompletedTrail(player))
    }

    @Test
    fun turnBuffer_queuesRapidOrthogonalSequenceWithoutDropping() {
        val buffer = TurnInputBuffer()
        var player = playerOnTopBorder()

        val first = buffer.enqueue(player, Direction.RIGHT)
        assertEquals(Direction.RIGHT, first)
        player = player.copy(direction = first!!)

        val second = buffer.enqueue(player, Direction.DOWN)
        assertNull(second)
        assertEquals(1, buffer.size)

        val popped = buffer.consumeAfterStep(player)
        assertEquals(Direction.DOWN, popped)
        assertEquals(0, buffer.size)
    }

    @Test
    fun turnBuffer_queuesTwoPendingTurnsInOrder() {
        val buffer = TurnInputBuffer(capacity = 2)
        var player = playerOnTopBorder()

        val first = buffer.enqueue(player, Direction.RIGHT)!!
        player = player.copy(direction = first)
        assertNull(buffer.enqueue(player, Direction.DOWN))
        assertNull(buffer.enqueue(player, Direction.LEFT))
        assertEquals(2, buffer.size)

        val next1 = buffer.consumeAfterStep(player)
        assertEquals(Direction.DOWN, next1)
        player = player.copy(direction = next1!!)

        val next2 = buffer.consumeAfterStep(player)
        assertEquals(Direction.LEFT, next2)
        assertEquals(0, buffer.size)
    }

    @Test
    fun turnBuffer_deduplicatesIdenticalConsecutiveDirections() {
        val buffer = TurnInputBuffer()
        var player = playerOnTopBorder()

        val first = buffer.enqueue(player, Direction.RIGHT)!!
        player = player.copy(direction = first)
        assertNull(buffer.enqueue(player, Direction.RIGHT))
        assertEquals(0, buffer.size)

        assertNull(buffer.enqueue(player, Direction.DOWN))
        assertNull(buffer.enqueue(player, Direction.DOWN))
        assertEquals(1, buffer.size)
    }

    @Test
    fun turnBuffer_rejectsReverseOffBorderEvenWhenQueued() {
        val buffer = TurnInputBuffer()
        var player = playerOnTopBorder().copy(
            position = GridPoint(4, 2),
            direction = Direction.DOWN,
            isOnBorder = false,
            trail = listOf(GridPoint(4, 1), GridPoint(4, 2)),
        )

        // First turn RIGHT is valid
        val first = buffer.enqueue(player, Direction.RIGHT)
        assertEquals(Direction.RIGHT, first)
        player = player.copy(direction = first!!)

        // Second turn LEFT is opposite of RIGHT while off-border -> rejected
        assertNull(buffer.enqueue(player, Direction.LEFT))
        assertEquals(0, buffer.size)
    }

    @Test
    fun turnBuffer_dropsQueuedReverseOncePlayerStepsOffBorder() {
        val buffer = TurnInputBuffer()
        val onBorder = playerOnTopBorder()

        // Starting from border, queue DOWN (into unclaimed) then UP (opposite)
        val first = buffer.enqueue(onBorder, Direction.DOWN)!!
        var player = onBorder.copy(direction = first)
        assertNull(buffer.enqueue(player, Direction.UP))

        // Player steps off border onto (4, 1) -> now isOnBorder = false
        player = player.copy(position = GridPoint(4, 1), isOnBorder = false, trail = listOf(GridPoint(4, 1)))
        val popped = buffer.consumeAfterStep(player)

        assertNull(popped)
    }

    @Test
    fun turnBuffer_respectsTwoSlotCapacityLimit() {
        val buffer = TurnInputBuffer(capacity = 2)
        val player = playerOnTopBorder().copy(direction = buffer.enqueue(playerOnTopBorder(), Direction.RIGHT)!!)

        buffer.enqueue(player, Direction.DOWN)
        buffer.enqueue(player, Direction.LEFT)
        buffer.enqueue(player, Direction.UP) // 3rd buffered turn exceeds 2-slot capacity

        assertEquals(2, buffer.size)
    }
}
