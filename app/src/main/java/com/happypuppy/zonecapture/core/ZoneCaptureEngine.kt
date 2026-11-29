package com.happypuppy.zonecapture.core

/**
 * Pure-Kotlin fixed-timestep simulation engine for ZoneCapture.
 */
class ZoneCaptureEngine(
    width: Int = ZoneGrid.DEFAULT_WIDTH,
    height: Int = ZoneGrid.DEFAULT_HEIGHT,
    val cellsPerSecond: Float = DEFAULT_CELLS_PER_SECOND,
) : ZoneSimulation {

    init {
        require(cellsPerSecond > 0f) { "cellsPerSecond must be positive" }
    }

    override val grid: ZoneGrid = ZoneGrid(width, height)

    override var player: PlayerState = PlayerController.resetPlayer(width)
        private set

    override var enemies: List<EnemyState> = emptyList()
        private set

    override var phase: GamePhase = GamePhase.READY
        private set

    override var score: Int = 0
        private set

    override var highScore: Int = 0
        private set

    override var lives: Int = INITIAL_LIVES
        private set

    override var level: Int = 1
        private set

    override var highestLevel: Int = 1
        private set

    override var percentCaptured: Int = 0
        private set

    override val targetPercent: Int = DEFAULT_TARGET_PERCENT

    override var difficulty: Difficulty = Difficulty.NORMAL
        private set

    override var dangerProximity: Float = 0f
        private set

    override var lastLevelBonus: Int = 0
        private set

    private val timestepDriver = FixedTimestepDriver(
        stepSeconds = FIXED_STEP_SECONDS,
        maxFrameDelta = MAX_FRAME_DELTA,
        maxSubStepsPerFrame = MAX_SUB_STEPS,
    )
    private val turnBuffer = TurnInputBuffer(capacity = 2)
    private val pendingEvents = ArrayList<SimEvent>(16)

    private var moveAccumulator: Float = 0f
    private var pendingImmediateStep: Boolean = false
    private var dangerPulseCooldown: Float = 0f
    private var runStartHighScore: Int = 0

    override fun setHighScoreSummary(highScore: Int, highestLevel: Int) {
        if (highScore > this.highScore) {
            this.highScore = highScore
        }
        if (phase == GamePhase.READY && this.highScore > runStartHighScore) {
            runStartHighScore = this.highScore
        }
        if (highestLevel > this.highestLevel) {
            this.highestLevel = highestLevel
        }
    }

    override fun startNewGame(difficulty: Difficulty, level: Int) {
        this.difficulty = difficulty
        this.level = level.coerceAtLeast(1)
        if (this.level > this.highestLevel) {
            this.highestLevel = this.level
        }
        this.runStartHighScore = this.highScore
        this.score = 0
        this.lives = INITIAL_LIVES
        this.percentCaptured = 0
        this.dangerProximity = 0f
        this.lastLevelBonus = 0

        grid.resetToBorderOnly()
        player = PlayerController.resetPlayer(grid.width)
        enemies = EnemySpawner.spawnForLevel(this.level, grid.width, grid.height, this.difficulty)

        resetLoopState(clearEvents = true)
        phase = GamePhase.PLAYING
    }

    override fun pause() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
            timestepDriver.reset()
            turnBuffer.clear()
        }
    }

    override fun resume() {
        if (phase == GamePhase.PAUSED) {
            timestepDriver.reset()
            phase = GamePhase.PLAYING
        }
    }

    override fun queueDirection(direction: Direction) {
        if (phase != GamePhase.PLAYING || direction == Direction.NONE) return

        val immediate = turnBuffer.enqueue(player, direction)
        if (immediate != null) {
            if (player.direction == Direction.NONE) {
                pendingImmediateStep = true
                moveAccumulator = 0f
            }
            player = player.copy(direction = immediate)
            pendingEvents.add(SimEvent.DirectionChanged(immediate))
        }
    }

    override fun continueNextLevel() {
        if (phase != GamePhase.LEVEL_COMPLETE) return

        level++
        if (level > highestLevel) {
            highestLevel = level
        }
        grid.resetToBorderOnly()
        player = PlayerController.resetPlayer(grid.width)
        enemies = EnemySpawner.spawnForLevel(level, grid.width, grid.height, difficulty)
        percentCaptured = 0
        dangerProximity = 0f

        resetLoopState(clearEvents = false)
        phase = GamePhase.PLAYING
    }

    override fun resetToReady() {
        grid.resetToBorderOnly()
        score = 0
        lives = INITIAL_LIVES
        level = 1
        percentCaptured = 0
        dangerProximity = 0f
        lastLevelBonus = 0
        player = PlayerController.resetPlayer(grid.width)
        enemies = EnemySpawner.spawnForLevel(level, grid.width, grid.height, difficulty)
        resetLoopState(clearEvents = true)
        phase = GamePhase.READY
    }

    override fun stepFrame(rawDeltaSeconds: Float) {
        if (phase != GamePhase.PLAYING) return
        timestepDriver.advance(rawDeltaSeconds) { dt ->
            if (phase == GamePhase.PLAYING) {
                stepFixed(dt)
            }
        }
    }

    /**
     * Deterministic single fixed-timestep tick exposed for unit testing.
     */
    fun stepFixed(dt: Float = FIXED_STEP_SECONDS) {
        if (phase != GamePhase.PLAYING) return

        stepPlayer(dt)
        enemies = EnemyUpdater.updateEnemies(grid, player, enemies, dt)

        val collision = CollisionDetection.checkCollisions(player, enemies)
        if (collision != null) {
            handleCollision(collision)
            return
        }

        updateDangerProximity(dt)
        checkTrailCapture()
    }

    override fun drainEvents(out: MutableList<SimEvent>) {
        if (pendingEvents.isEmpty()) return
        out.addAll(pendingEvents)
        pendingEvents.clear()
    }

    private fun stepPlayer(dt: Float) {
        if (player.direction == Direction.NONE) {
            moveAccumulator = 0f
            pendingImmediateStep = false
            return
        }

        if (pendingImmediateStep) {
            pendingImmediateStep = false
            moveAccumulator = 0f
        } else {
            moveAccumulator += dt * cellsPerSecond
            if (moveAccumulator < 1f) {
                return
            }
            moveAccumulator -= 1f
        }

        val outcome = PlayerController.moveInDirection(grid, player, player.direction)
        player = outcome.player
        if (outcome.trailStarted) {
            pendingEvents.add(SimEvent.TrailStarted(player.position))
        }

        val bufferedTurn = turnBuffer.consumeAfterStep(player)
        if (bufferedTurn != null) {
            player = player.copy(direction = bufferedTurn)
            pendingEvents.add(SimEvent.DirectionChanged(bufferedTurn))
        }
    }

    private fun handleCollision(hit: CollisionDetection.CollisionHit) {
        lives = (lives - 1).coerceAtLeast(0)
        pendingEvents.add(
            SimEvent.LifeLost(
                remainingLives = lives,
                impactPoint = hit.impactPoint,
                reason = hit.kind,
            ),
        )

        dangerProximity = 0f
        dangerPulseCooldown = 0f
        turnBuffer.clear()
        moveAccumulator = 0f
        pendingImmediateStep = false

        if (lives <= 0) {
            val isNewHigh = score > runStartHighScore
            if (score > highScore) {
                highScore = score
            }
            if (level > highestLevel) {
                highestLevel = level
            }
            phase = GamePhase.GAME_OVER
            timestepDriver.reset()
            pendingEvents.add(
                SimEvent.GameOver(
                    finalScore = score,
                    levelReached = level,
                    isNewHighScore = isNewHigh,
                ),
            )
            return
        }

        grid.clearTrail(player.trail)
        player = PlayerController.resetPlayer(grid.width)
    }

    private fun updateDangerProximity(dt: Float) {
        val reading = CollisionDetection.computeDangerProximity(player, enemies)
        dangerProximity = reading.intensity
        dangerPulseCooldown = (dangerPulseCooldown - dt).coerceAtLeast(0f)

        if (reading.intensity > 0f && dangerPulseCooldown <= 0f) {
            pendingEvents.add(
                SimEvent.DangerPulse(
                    minOrbDistance = reading.minOrbDistance,
                    intensity = reading.intensity,
                ),
            )
            dangerPulseCooldown = DANGER_COOLDOWN_MAX - (DANGER_COOLDOWN_SPAN * reading.intensity)
        } else if (reading.intensity <= 0f) {
            dangerPulseCooldown = 0f
        }
    }

    private fun checkTrailCapture() {
        if (!PlayerController.hasCompletedTrail(player)) return

        val capture = ZoneFillAlgorithm.performCapture(grid, player, enemies, percentCaptured)
        player = player.copy(trail = emptyList(), isOnBorder = true)
        dangerProximity = 0f
        dangerPulseCooldown = 0f

        if (capture != null && (capture.capturedCells.isNotEmpty() || capture.trailCells.isNotEmpty())) {
            score += capture.points
            if (score > highScore) {
                highScore = score
            }
            percentCaptured = capture.totalPercent
            pendingEvents.add(
                SimEvent.ZoneCaptured(
                    capturedCells = capture.capturedCells,
                    trailCells = capture.trailCells,
                    percentGain = capture.percentGain,
                    totalPercent = capture.totalPercent,
                    points = capture.points,
                    comboMultiplier = capture.comboMultiplier,
                    center = capture.center,
                ),
            )
        }

        if (percentCaptured >= targetPercent) {
            val bonus = level * LEVEL_BONUS_PER_LEVEL
            lastLevelBonus = bonus
            score += bonus
            if (score > highScore) {
                highScore = score
            }
            phase = GamePhase.LEVEL_COMPLETE
            turnBuffer.clear()
            moveAccumulator = 0f
            pendingImmediateStep = false
            timestepDriver.reset()
            pendingEvents.add(
                SimEvent.LevelCleared(
                    clearedLevel = level,
                    bonusPoints = bonus,
                ),
            )
        }
    }

    private fun resetLoopState(clearEvents: Boolean) {
        turnBuffer.clear()
        moveAccumulator = 0f
        pendingImmediateStep = false
        dangerPulseCooldown = 0f
        timestepDriver.reset()
        if (clearEvents) {
            pendingEvents.clear()
        }
    }

    companion object {
        const val DEFAULT_CELLS_PER_SECOND = 26f
        const val FIXED_STEP_SECONDS = 1f / 60f
        const val MAX_FRAME_DELTA = 0.05f
        const val MAX_SUB_STEPS = 4
        const val INITIAL_LIVES = 3
        const val DEFAULT_TARGET_PERCENT = 75
        const val LEVEL_BONUS_PER_LEVEL = 500
        private const val DANGER_COOLDOWN_MAX = 0.45f
        private const val DANGER_COOLDOWN_SPAN = 0.25f
    }
}
