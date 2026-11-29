package com.happypuppy.zonecapture.core

import kotlin.math.min

/**
 * Cell states on the ZoneCapture playfield.
 * Stored as raw bytes inside [ZoneGrid.cells] to avoid per-frame allocations.
 */
enum class CellType(val id: Byte) {
    UNCLAIMED(0),
    CLAIMED(1),
    TRAIL(2),
    BORDER(3),
    ;

    companion object {
        fun fromId(id: Byte): CellType = when (id.toInt()) {
            1 -> CLAIMED
            2 -> TRAIL
            3 -> BORDER
            else -> UNCLAIMED
        }
    }
}

/**
 * Grid-space cardinal movement directions in top-left origin coordinates.
 */
enum class Direction(val dx: Int, val dy: Int) {
    NONE(0, 0),
    UP(0, -1),
    DOWN(0, 1),
    LEFT(-1, 0),
    RIGHT(1, 0),
    ;

    fun opposite(): Direction = when (this) {
        NONE -> NONE
        UP -> DOWN
        DOWN -> UP
        LEFT -> RIGHT
        RIGHT -> LEFT
    }

    fun isOrthogonalTo(other: Direction): Boolean {
        if (this == NONE || other == NONE) return false
        return this != other && this != other.opposite()
    }
}

enum class Difficulty(
    val id: Int,
    val enemyCountMultiplier: Float,
    val enemySpeedMultiplier: Float,
    val displayName: String,
) {
    EASY(0, 0.5f, 0.75f, "Easy"),
    NORMAL(1, 1.0f, 1.0f, "Normal"),
    HARD(2, 1.5f, 1.35f, "Hard"),
    ;

    fun next(): Difficulty = when (this) {
        EASY -> NORMAL
        NORMAL -> HARD
        HARD -> EASY
    }

    companion object {
        fun fromId(id: Int): Difficulty = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class ControlMode(
    val id: Int,
    val displayName: String,
) {
    SWIPE(0, "Swipe"),
    DPAD(1, "D-Pad"),
    ;

    fun toggle(): ControlMode = if (this == SWIPE) DPAD else SWIPE

    companion object {
        fun fromId(id: Int): ControlMode = entries.firstOrNull { it.id == id } ?: SWIPE
    }
}

enum class GamePhase {
    READY,
    PLAYING,
    PAUSED,
    LEVEL_COMPLETE,
    GAME_OVER,
}

data class GridPoint(val x: Int, val y: Int)

data class Vec2f(val x: Float, val y: Float)

data class PlayerState(
    val position: GridPoint,
    val direction: Direction,
    val isOnBorder: Boolean,
    val trail: List<GridPoint>,
)

enum class EnemyType {
    ORB,
    TRACER,
}

data class EnemyState(
    val id: Int,
    val type: EnemyType,
    val position: Vec2f,
    val velocity: Vec2f,
    val radius: Float,
    val targetPosition: GridPoint? = null,
)

enum class CollisionKind {
    SELF_TRAIL,
    ORB_TRAIL,
    TRACER_PLAYER,
}

sealed interface SimEvent {
    data class TrailStarted(val startCell: GridPoint) : SimEvent
    data class DirectionChanged(val direction: Direction) : SimEvent
    data class ZoneCaptured(
        val capturedCells: List<GridPoint>,
        val trailCells: List<GridPoint>,
        val percentGain: Int,
        val totalPercent: Int,
        val points: Int,
        val comboMultiplier: Float,
        val center: Vec2f,
    ) : SimEvent

    data class DangerPulse(val minOrbDistance: Float, val intensity: Float) : SimEvent
    data class LifeLost(
        val remainingLives: Int,
        val impactPoint: Vec2f,
        val reason: CollisionKind,
    ) : SimEvent

    data class LevelCleared(val clearedLevel: Int, val bonusPoints: Int) : SimEvent
    data class GameOver(
        val finalScore: Int,
        val levelReached: Int,
        val isNewHighScore: Boolean,
    ) : SimEvent
}

/**
 * Fixed-timestep accumulator ensuring identical arcade physics on 60 Hz, 90 Hz,
 * and 120 Hz Android displays while preventing tunneling after app pauses.
 */
class FixedTimestepDriver(
    val stepSeconds: Float = 1f / 60f,
    val maxFrameDelta: Float = 0.05f,
    val maxSubStepsPerFrame: Int = 4,
) {
    private var accumulator: Float = 0f

    fun advance(rawDeltaSeconds: Float, onFixedStep: (dt: Float) -> Unit): Int {
        if (!rawDeltaSeconds.isFinite() || rawDeltaSeconds <= 0f) return 0
        val clamped = min(rawDeltaSeconds, maxFrameDelta)
        accumulator += clamped
        var steps = 0
        while (accumulator >= stepSeconds && steps < maxSubStepsPerFrame) {
            onFixedStep(stepSeconds)
            accumulator -= stepSeconds
            steps++
        }
        if (steps == maxSubStepsPerFrame) {
            accumulator = 0f
        }
        return steps
    }

    fun reset() {
        accumulator = 0f
    }
}
