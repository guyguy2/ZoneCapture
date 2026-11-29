package com.happypuppy.zonecapture.core

/**
 * Pure-Kotlin simulation interface shared by core/, render/, input/, audio/, and ui/.
 */
interface ZoneSimulation {
    val grid: ZoneGrid
    val player: PlayerState
    val enemies: List<EnemyState>
    val phase: GamePhase
    val score: Int
    val highScore: Int
    val lives: Int
    val level: Int
    val highestLevel: Int
    val percentCaptured: Int
    val targetPercent: Int
    val difficulty: Difficulty
    val dangerProximity: Float
    val lastLevelBonus: Int

    fun setHighScoreSummary(highScore: Int, highestLevel: Int)
    fun startNewGame(difficulty: Difficulty, level: Int = 1)
    fun pause()
    fun resume()
    fun queueDirection(direction: Direction)
    fun continueNextLevel()
    fun resetToReady()
    fun stepFrame(rawDeltaSeconds: Float)
    fun drainEvents(out: MutableList<SimEvent>)
}

/**
 * Minimal baseline stub so render/, ui/, and AndroidLauncher compile cleanly
 * before Worker 1 delivers the full ZoneCaptureEngine implementation.
 */
class StubZoneSimulation(
    width: Int = ZoneGrid.DEFAULT_WIDTH,
    height: Int = ZoneGrid.DEFAULT_HEIGHT,
) : ZoneSimulation {
    override val grid: ZoneGrid = ZoneGrid(width, height)
    override var player: PlayerState = PlayerState(
        position = GridPoint(width / 2, 0),
        direction = Direction.NONE,
        isOnBorder = true,
        trail = emptyList(),
    )
        private set
    override val enemies: List<EnemyState> = emptyList()
    override var phase: GamePhase = GamePhase.READY
        private set
    override var score: Int = 0
        private set
    override var highScore: Int = 0
        private set
    override var lives: Int = 3
        private set
    override var level: Int = 1
        private set
    override var highestLevel: Int = 1
        private set
    override var percentCaptured: Int = 0
        private set
    override val targetPercent: Int = 75
    override var difficulty: Difficulty = Difficulty.NORMAL
        private set
    override val dangerProximity: Float = 0f
    override val lastLevelBonus: Int = 0

    override fun setHighScoreSummary(highScore: Int, highestLevel: Int) {
        if (highScore > this.highScore) this.highScore = highScore
        if (highestLevel > this.highestLevel) this.highestLevel = highestLevel
    }

    override fun startNewGame(difficulty: Difficulty, level: Int) {
        this.difficulty = difficulty
        this.level = level.coerceAtLeast(1)
        this.score = 0
        this.lives = 3
        this.percentCaptured = 0
        this.grid.resetToBorderOnly()
        this.player = PlayerState(
            position = GridPoint(grid.width / 2, 0),
            direction = Direction.NONE,
            isOnBorder = true,
            trail = emptyList(),
        )
        this.phase = GamePhase.PLAYING
    }

    override fun pause() {
        if (phase == GamePhase.PLAYING) phase = GamePhase.PAUSED
    }

    override fun resume() {
        if (phase == GamePhase.PAUSED) phase = GamePhase.PLAYING
    }

    override fun queueDirection(direction: Direction) {
        if (phase != GamePhase.PLAYING) return
        player = player.copy(direction = direction)
    }

    override fun continueNextLevel() {
        if (phase == GamePhase.LEVEL_COMPLETE) {
            level++
            grid.resetToBorderOnly()
            phase = GamePhase.PLAYING
        }
    }

    override fun resetToReady() {
        grid.resetToBorderOnly()
        score = 0
        lives = 3
        level = 1
        percentCaptured = 0
        phase = GamePhase.READY
    }

    override fun stepFrame(rawDeltaSeconds: Float) = Unit

    override fun drainEvents(out: MutableList<SimEvent>) = Unit
}
