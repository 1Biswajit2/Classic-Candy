package com.example.game.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.game.audio.AudioManager
import com.example.game.board.BoardEngine
import com.example.game.board.MatchFinder
import com.example.game.board.PowerUpManager
import com.example.game.diagnostics.ErrorHandler
import com.example.game.diagnostics.ErrorRecord
import com.example.game.diagnostics.ErrorSeverity
import com.example.game.levels.LevelConfig
import com.example.game.levels.LevelObjective
import com.example.game.levels.LevelRepository
import com.example.game.model.BoardState
import com.example.game.model.BoosterType
import com.example.game.model.CandyTile
import com.example.game.model.GridPosition
import com.example.game.model.ScorePopup
import com.example.game.model.SpecialType
import com.example.game.model.VisualEffectEvent
import com.example.game.rewards.DailyClaimResult
import com.example.game.rewards.DailyRewardManager
import com.example.game.save.LevelProgress
import com.example.game.save.PlayerSaveData
import com.example.game.save.SaveLoadOutcome
import com.example.game.save.SaveManager
import com.example.game.updates.ContentUpdateManager
import com.example.game.updates.UpdateCheckResult
import com.example.game.updates.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class AppScreen {
    HOME,
    LEVEL_MAP,
    GAMEPLAY,
    DAILY_REWARDS,
    SETTINGS
}

data class GameplayUiState(
    val level: LevelConfig,
    val board: List<List<CandyTile?>>,
    val boardState: BoardState = BoardState.INITIALIZING,
    val score: Int = 0,
    val movesRemaining: Int = level.maxMoves,
    val comboCount: Int = 0,
    val selectedPosition: GridPosition? = null,
    val activeBooster: BoosterType? = null,
    val clearingPositions: Set<GridPosition> = emptySet(),
    val swappingPair: Pair<GridPosition, GridPosition>? = null,
    val hintPair: Pair<GridPosition, GridPosition>? = null,
    val objectiveProgress: Int = 0,
    val activeEffects: List<VisualEffectEvent> = emptyList(),
    val scorePopups: List<ScorePopup> = emptyList(),
    val lastEarnedStars: Int = 0,
    val lastEarnedCoins: Int = 0,
    val statusBanner: String? = null
) {
    val isObjectiveMet: Boolean
        get() = when (val obj = level.specialObjective) {
            null -> true
            is LevelObjective.CollectCandy -> objectiveProgress >= obj.targetCount
            is LevelObjective.CreateSpecials -> objectiveProgress >= obj.targetCount
        }

    val currentStars: Int
        get() = level.calculateStars(score)
}

data class ClassicCandyUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val saveData: PlayerSaveData = PlayerSaveData(),
    val allLevels: List<LevelConfig> = emptyList(),
    val levelsValidatedCount: Int = 0,
    val allLevelsValid: Boolean = true,
    val canClaimDailyReward: Boolean = true,
    val activeDailyRewardDay: Int = 1,
    val dailyRewardBanner: String? = null,
    val gameplay: GameplayUiState? = null,
    val updateStatus: UpdateCheckResult? = null,
    val isCheckingUpdates: Boolean = false,
    val lastUpdateCheckLabel: String = "Not checked yet",
    val hasBackup: Boolean = false,
    val toastMessage: String? = null,
    val diagnosticRecords: List<ErrorRecord> = emptyList(),
    val appVersion: String = BuildConfig.VERSION_NAME
)

class ClassicCandyViewModel(application: Application) : AndroidViewModel(application) {

    private val levelRepository by lazy { LevelRepository() }
    private val saveManager by lazy { SaveManager(File(application.filesDir, "saves")) }
    private val dailyRewardManager = DailyRewardManager()
    private val boardEngine = BoardEngine()
    private val updateManager by lazy { UpdateManager(cacheDir = File(application.cacheDir, "updates")) }
    private val contentUpdateManager by lazy { ContentUpdateManager(levelRepository, updateManager) }
    private val audioManager = AudioManager()

    // Guarantees no two board operations ever execute simultaneously
    private val boardMutex = Mutex()
    private val popupIdGen = AtomicLong(1L)

    // Internal mutable grid guarded exclusively by boardMutex
    private var internalGrid: Array<Array<CandyTile?>> =
        Array(BoardEngine.DEFAULT_ROWS) { arrayOfNulls(BoardEngine.DEFAULT_COLS) }

    private var periodicUpdateJob: Job? = null
    private var debouncedSaveJob: Job? = null

    private val _uiState = MutableStateFlow(ClassicCandyUiState())
    val uiState: StateFlow<ClassicCandyUiState> = _uiState.asStateFlow()

    init {
        initializeAppAsync()
    }

    private fun initializeAppAsync() {
        // Observe centralized error records immediately
        viewModelScope.launch {
            ErrorHandler.records.collect { records ->
                _uiState.update { it.copy(diagnosticRecords = records) }
            }
        }

        // Perform level generation/validation, Moshi JSON load, and disk I/O off the main thread
        // so MainActivity renders its first frame immediately with zero SurfaceSyncGroup stalls.
        viewModelScope.launch(Dispatchers.IO) {
            val levels = levelRepository.getAllLevels()
            val report = levelRepository.validationReport
            if (!report.isValid) {
                ErrorHandler.reportError(
                    category = "LevelValidator",
                    message = "Level validation errors: ${report.errors.firstOrNull()}",
                    severity = ErrorSeverity.CRITICAL
                )
            }

            val outcome = saveManager.load()
            val recoveryToast = (outcome as? SaveLoadOutcome.RecoveredFromBackup)?.reason
            val loadedSave = when (outcome) {
                is SaveLoadOutcome.Loaded -> outcome.data
                is SaveLoadOutcome.RecoveredFromBackup -> outcome.data
                is SaveLoadOutcome.CreatedFresh -> outcome.data
            }
            val backupExists = saveManager.hasBackupAvailable()

            _uiState.update {
                it.copy(
                    saveData = loadedSave,
                    allLevels = levels,
                    levelsValidatedCount = report.totalLevelsChecked,
                    allLevelsValid = report.isValid,
                    canClaimDailyReward = dailyRewardManager.canClaimToday(loadedSave.dailyRewardState),
                    activeDailyRewardDay = dailyRewardManager.getActiveRewardDay(loadedSave.dailyRewardState),
                    hasBackup = backupExists,
                    toastMessage = recoveryToast ?: it.toastMessage
                )
            }

            // Start audio smoothly after initial frame settles
            delay(200L)
            audioManager.configure(
                soundEnabled = loadedSave.soundEnabled,
                musicEnabled = loadedSave.musicEnabled,
                musicVolume = loadedSave.musicVolume,
                soundVolume = loadedSave.soundVolume
            )

            // Non-blocking startup update check + battery-conscious periodic check
            checkForUpdatesSilently()
        }

        periodicUpdateJob = viewModelScope.launch {
            while (true) {
                delay(30L * 60L * 1000L)
                if (_uiState.value.currentScreen != AppScreen.GAMEPLAY) {
                    checkForUpdatesSilently()
                }
            }
        }
    }

    fun onAppPause() {
        audioManager.onAppPause()
    }

    fun onAppResume() {
        audioManager.onAppResume()
        refreshDailyRewardState()
    }

    override fun onCleared() {
        periodicUpdateJob?.cancel()
        audioManager.release()
        super.onCleared()
    }

    fun navigateTo(screen: AppScreen) {
        audioManager.playButtonClick()
        audioManager.onSceneChanged(isGameplay = screen == AppScreen.GAMEPLAY)
        _uiState.update {
            it.copy(
                currentScreen = screen,
                dailyRewardBanner = null
            )
        }
        if (screen == AppScreen.HOME) {
            refreshDailyRewardState()
            checkForUpdatesSilently()
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun startLevel(levelId: Int) {
        val unlocked = _uiState.value.saveData.unlockedLevel
        if (levelId > unlocked) {
            _uiState.update { it.copy(toastMessage = "Complete Level ${levelId - 1} to unlock Level $levelId!") }
            return
        }

        val config = levelRepository.getLevel(levelId)
        audioManager.playButtonClick()
        audioManager.onSceneChanged(isGameplay = true)

        viewModelScope.launch {
            boardMutex.withLock {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.GAMEPLAY,
                        gameplay = GameplayUiState(
                            level = config,
                            board = List(BoardEngine.DEFAULT_ROWS) { List(BoardEngine.DEFAULT_COLS) { null } },
                            boardState = BoardState.INITIALIZING,
                            movesRemaining = config.maxMoves
                        )
                    )
                }

                internalGrid = boardEngine.generatePlayableBoard(config.availableCandyTypes())
                delay(120L)

                _uiState.update { state ->
                    state.copy(
                        gameplay = state.gameplay?.copy(
                            board = snapshotGrid(),
                            boardState = BoardState.IDLE,
                            statusBanner = if (config.specialObjective != null) objectiveInstruction(config.specialObjective) else null
                        )
                    )
                }
            }
        }
    }

    fun onTileTapped(pos: GridPosition) {
        val gp = _uiState.value.gameplay ?: return
        if (gp.boardState != BoardState.IDLE) return

        // Handle active targeted booster
        val booster = gp.activeBooster
        if (booster != null) {
            applyTargetedBooster(booster, pos)
            return
        }

        val currentSelected = gp.selectedPosition
        if (currentSelected == null) {
            audioManager.playCandySelect()
            _uiState.update { it.copy(gameplay = gp.copy(selectedPosition = pos, hintPair = null)) }
        } else if (currentSelected == pos) {
            audioManager.playCandySelect()
            _uiState.update { it.copy(gameplay = gp.copy(selectedPosition = null)) }
        } else if (currentSelected.isAdjacentTo(pos)) {
            attemptSwap(currentSelected, pos)
        } else {
            audioManager.playCandySelect()
            _uiState.update { it.copy(gameplay = gp.copy(selectedPosition = pos, hintPair = null)) }
        }
    }

    fun onTileSwiped(from: GridPosition, to: GridPosition) {
        val gp = _uiState.value.gameplay ?: return
        if (gp.boardState != BoardState.IDLE) return
        if (gp.activeBooster != null) return
        if (!from.isWithinBounds(boardEngine.rows, boardEngine.cols) ||
            !to.isWithinBounds(boardEngine.rows, boardEngine.cols)
        ) return
        if (!from.isAdjacentTo(to)) return
        attemptSwap(from, to)
    }

    fun requestHint() {
        val gp = _uiState.value.gameplay ?: return
        if (gp.boardState != BoardState.IDLE) return
        viewModelScope.launch {
            boardMutex.withLock {
                val moves = MatchFinder.findValidMoves(internalGrid)
                val first = moves.firstOrNull()
                if (first != null) {
                    audioManager.playButtonClick()
                    _uiState.update { s ->
                        s.copy(gameplay = s.gameplay?.copy(hintPair = first, selectedPosition = null))
                    }
                } else {
                    performShuffleLocked("No moves available — Shuffling!")
                }
            }
        }
    }

    fun selectOrTriggerBooster(booster: BoosterType) {
        val gp = _uiState.value.gameplay ?: return
        if (gp.boardState != BoardState.IDLE) return

        val count = _uiState.value.saveData.boosterInventory[booster] ?: 0
        if (count <= 0) {
            // Allow buying immediately with Coins if player has enough
            val coins = _uiState.value.saveData.totalCoins
            if (coins >= booster.coinCost) {
                buyBooster(booster)
                _uiState.update { it.copy(toastMessage = "Purchased 1x ${booster.displayName}!") }
            } else {
                _uiState.update {
                    it.copy(toastMessage = "Need ${booster.coinCost} coins for ${booster.displayName} (You have $coins).")
                }
                return
            }
        }

        if (booster == BoosterType.SHUFFLE) {
            consumeBooster(BoosterType.SHUFFLE)
            viewModelScope.launch {
                boardMutex.withLock {
                    performShuffleLocked("Board Shuffled!")
                }
            }
            return
        }

        audioManager.playButtonClick()
        val toggled = if (gp.activeBooster == booster) null else booster
        val banner = when (toggled) {
            BoosterType.HAMMER -> "Tap any candy to smash with Hammer"
            BoosterType.STRIPED_CANDY -> "Tap a candy to turn it into Striped Candy"
            BoosterType.WRAPPED_CANDY -> "Tap a candy to turn it into Wrapped Candy"
            BoosterType.RAINBOW_BOMB -> "Tap a candy to turn it into Rainbow Bomb"
            else -> null
        }
        _uiState.update { s ->
            s.copy(
                gameplay = s.gameplay?.copy(
                    activeBooster = toggled,
                    selectedPosition = null,
                    statusBanner = banner
                )
            )
        }
    }

    private fun applyTargetedBooster(booster: BoosterType, pos: GridPosition) {
        viewModelScope.launch {
            boardMutex.withLock {
                val gp = _uiState.value.gameplay ?: return@withLock
                if (gp.boardState != BoardState.IDLE) return@withLock
                val targetTile = internalGrid[pos.row][pos.col] ?: return@withLock

                if (!consumeBooster(booster)) return@withLock

                when (booster) {
                    BoosterType.HAMMER -> {
                        audioManager.playSpecialCandy()
                        _uiState.update { s ->
                            s.copy(
                                gameplay = s.gameplay?.copy(
                                    activeBooster = null,
                                    statusBanner = null,
                                    boardState = BoardState.CLEARING
                                )
                            )
                        }
                        val resolution = PowerUpManager.resolveHammerBooster(internalGrid, pos)
                        processClearAndCascadeLocked(
                            clearedPositions = resolution.clearedPositions,
                            matchGroups = emptyList(),
                            bonusPoints = resolution.bonusPoints + 100,
                            visualEvents = resolution.visualEvents,
                            initialCombo = 1
                        )
                        finalizeTurnLocked()
                    }

                    BoosterType.STRIPED_CANDY -> {
                        audioManager.playSpecialCandy()
                        val special = if ((pos.row + pos.col) % 2 == 0) {
                            SpecialType.STRIPED_HORIZONTAL
                        } else {
                            SpecialType.STRIPED_VERTICAL
                        }
                        internalGrid[pos.row][pos.col] = targetTile.copy(special = special)
                        incrementSpecialObjectiveIfNeeded(1)
                        _uiState.update { s ->
                            s.copy(
                                gameplay = s.gameplay?.copy(
                                    board = snapshotGrid(),
                                    activeBooster = null,
                                    statusBanner = "Striped Candy ready!"
                                )
                            )
                        }
                    }

                    BoosterType.WRAPPED_CANDY -> {
                        audioManager.playSpecialCandy()
                        internalGrid[pos.row][pos.col] = targetTile.copy(special = SpecialType.WRAPPED)
                        incrementSpecialObjectiveIfNeeded(1)
                        _uiState.update { s ->
                            s.copy(
                                gameplay = s.gameplay?.copy(
                                    board = snapshotGrid(),
                                    activeBooster = null,
                                    statusBanner = "Wrapped Candy ready!"
                                )
                            )
                        }
                    }

                    BoosterType.RAINBOW_BOMB -> {
                        audioManager.playSpecialCandy()
                        internalGrid[pos.row][pos.col] = targetTile.copy(special = SpecialType.RAINBOW_BOMB)
                        incrementSpecialObjectiveIfNeeded(1)
                        _uiState.update { s ->
                            s.copy(
                                gameplay = s.gameplay?.copy(
                                    board = snapshotGrid(),
                                    activeBooster = null,
                                    statusBanner = "Rainbow Bomb ready!"
                                )
                            )
                        }
                    }

                    BoosterType.SHUFFLE -> Unit
                }
            }
        }
    }

    private fun attemptSwap(a: GridPosition, b: GridPosition) {
        viewModelScope.launch {
            boardMutex.withLock {
                val gp = _uiState.value.gameplay ?: return@withLock
                if (gp.boardState != BoardState.IDLE) return@withLock

                val tileA = internalGrid[a.row][a.col] ?: return@withLock
                val tileB = internalGrid[b.row][b.col] ?: return@withLock

                // State: SWAPPING
                audioManager.playSwap()
                _uiState.update { s ->
                    s.copy(
                        gameplay = s.gameplay?.copy(
                            boardState = BoardState.SWAPPING,
                            selectedPosition = null,
                            hintPair = null,
                            swappingPair = a to b,
                            statusBanner = null
                        )
                    )
                }

                boardEngine.swapTiles(internalGrid, a, b)
                _uiState.update { s ->
                    s.copy(gameplay = s.gameplay?.copy(board = snapshotGrid()))
                }
                delay(150L)

                // State: CHECKING_MATCHES
                _uiState.update { s ->
                    s.copy(gameplay = s.gameplay?.copy(boardState = BoardState.CHECKING_MATCHES, swappingPair = null))
                }

                // Special swap check (Rainbow Bomb or two Specials swapped)
                if (MatchFinder.isSpecialSwap(tileA, tileB)) {
                    decrementMoveLocked()
                    if (tileA.special == SpecialType.RAINBOW_BOMB || tileB.special == SpecialType.RAINBOW_BOMB) {
                        audioManager.playRainbowBomb()
                    } else {
                        audioManager.playSpecialCandy()
                    }
                    val resolution = PowerUpManager.resolveSpecialSwap(internalGrid, a, b)
                    processClearAndCascadeLocked(
                        clearedPositions = resolution.clearedPositions,
                        matchGroups = emptyList(),
                        bonusPoints = resolution.bonusPoints,
                        visualEvents = resolution.visualEvents,
                        initialCombo = 1
                    )
                    finalizeTurnLocked()
                    return@withLock
                }

                val matches = MatchFinder.findAllMatches(internalGrid, preferredSpawnPositions = setOf(b, a))
                if (matches.isEmpty()) {
                    // Reverse invalid swap safely without losing a move
                    audioManager.playInvalidSwap()
                    boardEngine.swapTiles(internalGrid, a, b)
                    _uiState.update { s ->
                        s.copy(
                            gameplay = s.gameplay?.copy(
                                board = snapshotGrid(),
                                boardState = BoardState.SWAPPING,
                                swappingPair = b to a
                            )
                        )
                    }
                    delay(140L)
                    _uiState.update { s ->
                        s.copy(
                            gameplay = s.gameplay?.copy(
                                boardState = BoardState.IDLE,
                                swappingPair = null
                            )
                        )
                    }
                    return@withLock
                }

                // Valid swap -> consume 1 move and run full cascade loop
                decrementMoveLocked()
                runMatchCascadeLoopLocked(initialMatches = matches)
                finalizeTurnLocked()
            }
        }
    }

    private suspend fun runMatchCascadeLoopLocked(initialMatches: List<com.example.game.model.MatchGroup>) {
        var currentMatches = initialMatches
        var combo = 1
        var guard = 0

        while (currentMatches.isNotEmpty() && guard < 40) {
            guard++
            val baseCells = currentMatches.flatMap { it.cells }.toSet()
            val spawnPositions = currentMatches.mapNotNull { it.spawnPosition }.toSet()
            val resolution = PowerUpManager.expandClearsWithSpecials(
                grid = internalGrid,
                initialPositions = baseCells,
                protectedSpawnPositions = spawnPositions
            )

            val specialsCreated = currentMatches.count { it.spawnSpecial != SpecialType.NONE }
            if (specialsCreated > 0) {
                incrementSpecialObjectiveIfNeeded(specialsCreated)
            }

            val hasRainbow = currentMatches.any { it.spawnSpecial == SpecialType.RAINBOW_BOMB }
            val hasFourOrWrapped = currentMatches.any {
                it.spawnSpecial == SpecialType.STRIPED_HORIZONTAL ||
                    it.spawnSpecial == SpecialType.STRIPED_VERTICAL ||
                    it.spawnSpecial == SpecialType.WRAPPED
            }

            when {
                hasRainbow -> audioManager.playFiveCandyMatch()
                resolution.triggeredSpecialsCount > 0 -> audioManager.playSpecialCandy()
                hasFourOrWrapped -> audioManager.playFourCandyMatch()
                combo >= 2 -> audioManager.playComboChain(combo)
                else -> audioManager.playMatch(combo)
            }

            val events = mutableListOf<VisualEffectEvent>()
            events.addAll(resolution.visualEvents)
            events.add(VisualEffectEvent.CandyBurst(resolution.clearedPositions, currentMatches.firstOrNull()?.candyType))
            if (combo >= 2) {
                events.add(VisualEffectEvent.ComboBanner(combo))
            }

            processClearStepLocked(
                clearedPositions = resolution.clearedPositions,
                matchGroups = currentMatches,
                bonusPoints = resolution.bonusPoints + specialsCreated * 100,
                visualEvents = events,
                combo = combo
            )

            // State: CASCADING
            _uiState.update { s ->
                s.copy(gameplay = s.gameplay?.copy(boardState = BoardState.CASCADING))
            }
            currentMatches = MatchFinder.findAllMatches(internalGrid)
            combo++
        }
    }

    private suspend fun processClearAndCascadeLocked(
        clearedPositions: Set<GridPosition>,
        matchGroups: List<com.example.game.model.MatchGroup>,
        bonusPoints: Int,
        visualEvents: List<VisualEffectEvent>,
        initialCombo: Int
    ) {
        processClearStepLocked(clearedPositions, matchGroups, bonusPoints, visualEvents, initialCombo)

        _uiState.update { s ->
            s.copy(gameplay = s.gameplay?.copy(boardState = BoardState.CASCADING))
        }
        val cascadeMatches = MatchFinder.findAllMatches(internalGrid)
        if (cascadeMatches.isNotEmpty()) {
            runMatchCascadeLoopLocked(cascadeMatches)
        }
    }

    private suspend fun processClearStepLocked(
        clearedPositions: Set<GridPosition>,
        matchGroups: List<com.example.game.model.MatchGroup>,
        bonusPoints: Int,
        visualEvents: List<VisualEffectEvent>,
        combo: Int
    ) {
        val gp = _uiState.value.gameplay ?: return
        val level = gp.level

        // Count color objective progress before tiles are removed
        val colorObj = level.specialObjective as? LevelObjective.CollectCandy
        var collectedTargetColor = 0
        if (colorObj != null) {
            for (pos in clearedPositions) {
                val t = internalGrid[pos.row][pos.col]
                if (t != null && t.type == colorObj.candyType) {
                    collectedTargetColor++
                }
            }
        }

        // State: CLEARING
        val gainedPoints = boardEngine.calculatePoints(clearedPositions.size, bonusPoints, combo)
        val anchor = clearedPositions.firstOrNull() ?: GridPosition(3, 3)
        val popup = ScorePopup(
            id = popupIdGen.getAndIncrement(),
            row = anchor.row,
            col = anchor.col,
            points = gainedPoints,
            label = if (combo >= 2) "${combo}x Combo!" else null
        )

        _uiState.update { s ->
            val current = s.gameplay ?: return@update s
            s.copy(
                gameplay = current.copy(
                    boardState = BoardState.CLEARING,
                    clearingPositions = clearedPositions,
                    comboCount = combo,
                    score = current.score + gainedPoints,
                    objectiveProgress = current.objectiveProgress + collectedTargetColor,
                    activeEffects = visualEvents,
                    scorePopups = (current.scorePopups + popup).takeLast(4)
                )
            )
        }
        delay(210L)

        boardEngine.clearAndSpawnSpecials(internalGrid, clearedPositions, matchGroups)

        // State: FALLING
        boardEngine.applyGravity(internalGrid)
        _uiState.update { s ->
            s.copy(
                gameplay = s.gameplay?.copy(
                    board = snapshotGrid(),
                    boardState = BoardState.FALLING,
                    clearingPositions = emptySet()
                )
            )
        }
        delay(145L)

        // State: REFILLING
        boardEngine.refillEmptyCells(internalGrid, level.availableCandyTypes())
        _uiState.update { s ->
            s.copy(
                gameplay = s.gameplay?.copy(
                    board = snapshotGrid(),
                    boardState = BoardState.REFILLING,
                    activeEffects = emptyList()
                )
            )
        }
        delay(145L)
    }

    private suspend fun finalizeTurnLocked() {
        val gp = _uiState.value.gameplay ?: return
        val level = gp.level

        // Check level completion: Target score reached AND special objective met
        if (gp.score >= level.targetScore && gp.isObjectiveMet) {
            // Bonus points for remaining moves!
            val moveBonus = gp.movesRemaining * 250
            val finalScore = gp.score + moveBonus
            val stars = level.calculateStars(finalScore).coerceAtLeast(1)
            val coinsAwarded = level.coinReward + (stars * 15)

            audioManager.playLevelComplete()
            viewModelScope.launch {
                for (s in 1..stars) {
                    delay(260L)
                    audioManager.playStarCelebration(s)
                }
                delay(180L)
                audioManager.playCoinCollect()
            }
            persistLevelCompletion(level.levelId, finalScore, stars, coinsAwarded)

            _uiState.update { s ->
                s.copy(
                    gameplay = s.gameplay?.copy(
                        score = finalScore,
                        boardState = BoardState.LEVEL_COMPLETE,
                        lastEarnedStars = stars,
                        lastEarnedCoins = coinsAwarded,
                        comboCount = 0,
                        scorePopups = emptyList(),
                        statusBanner = if (moveBonus > 0) "+$moveBonus Remaining Moves Bonus!" else null
                    )
                )
            }
            return
        }

        // Check Game Over
        if (gp.movesRemaining <= 0) {
            audioManager.playGameOver()
            _uiState.update { s ->
                s.copy(
                    gameplay = s.gameplay?.copy(
                        boardState = BoardState.GAME_OVER,
                        comboCount = 0,
                        scorePopups = emptyList()
                    )
                )
            }
            return
        }

        // Ensure at least one valid move exists; shuffle automatically if deadlocked
        if (MatchFinder.findValidMoves(internalGrid).isEmpty()) {
            performShuffleLocked("No moves left — Auto-shuffling!")
        } else {
            _uiState.update { s ->
                s.copy(
                    gameplay = s.gameplay?.copy(
                        boardState = BoardState.IDLE,
                        comboCount = 0
                    )
                )
            }
        }
    }

    private suspend fun performShuffleLocked(banner: String) {
        boardEngine.shuffleBoard(internalGrid)
        audioManager.playSpecialCandy()
        _uiState.update { s ->
            s.copy(
                gameplay = s.gameplay?.copy(
                    board = snapshotGrid(),
                    boardState = BoardState.IDLE,
                    activeEffects = listOf(VisualEffectEvent.BoardShuffled),
                    statusBanner = banner,
                    selectedPosition = null,
                    hintPair = null
                )
            )
        }
        delay(500L)
        _uiState.update { s ->
            s.copy(gameplay = s.gameplay?.copy(activeEffects = emptyList()))
        }
    }

    private fun decrementMoveLocked() {
        _uiState.update { s ->
            val current = s.gameplay ?: return@update s
            s.copy(gameplay = current.copy(movesRemaining = (current.movesRemaining - 1).coerceAtLeast(0)))
        }
    }

    private fun incrementSpecialObjectiveIfNeeded(delta: Int) {
        _uiState.update { s ->
            val current = s.gameplay ?: return@update s
            if (current.level.specialObjective is LevelObjective.CreateSpecials) {
                s.copy(gameplay = current.copy(objectiveProgress = current.objectiveProgress + delta))
            } else {
                s
            }
        }
    }

    private fun persistLevelCompletion(levelId: Int, finalScore: Int, stars: Int, coinsAwarded: Int) {
        val currentSave = _uiState.value.saveData
        val existing = currentSave.completedLevels[levelId]
        val updatedProgress = LevelProgress(
            levelId = levelId,
            bestScore = maxOf(existing?.bestScore ?: 0, finalScore),
            starsEarned = maxOf(existing?.starsEarned ?: 0, stars)
        )
        val updatedCompleted = currentSave.completedLevels.toMutableMap().apply {
            put(levelId, updatedProgress)
        }
        val nextUnlocked = maxOf(
            currentSave.unlockedLevel,
            (levelId + 1).coerceAtMost(levelRepository.getTotalLevelCount())
        )
        val updatedSave = currentSave.copy(
            unlockedLevel = nextUnlocked,
            completedLevels = updatedCompleted,
            totalCoins = currentSave.totalCoins + coinsAwarded,
            tutorialCompleted = true
        )
        persistSave(updatedSave)
    }

    private fun consumeBooster(booster: BoosterType): Boolean {
        val save = _uiState.value.saveData
        val currentQty = save.boosterInventory[booster] ?: 0
        if (currentQty <= 0) return false
        val updatedInv = save.boosterInventory.toMutableMap().apply {
            put(booster, currentQty - 1)
        }
        persistSave(save.copy(boosterInventory = updatedInv))
        return true
    }

    fun buyBooster(booster: BoosterType) {
        val save = _uiState.value.saveData
        if (save.totalCoins < booster.coinCost) {
            _uiState.update { it.copy(toastMessage = "Not enough coins for ${booster.displayName}.") }
            return
        }
        audioManager.playCoinCollect()
        val updatedInv = save.boosterInventory.toMutableMap().apply {
            put(booster, (this[booster] ?: 0) + 1)
        }
        persistSave(
            save.copy(
                totalCoins = save.totalCoins - booster.coinCost,
                boosterInventory = updatedInv
            )
        )
        _uiState.update { it.copy(toastMessage = "Added 1x ${booster.displayName} to inventory!") }
    }

    fun claimDailyReward() {
        val currentSave = _uiState.value.saveData
        when (val result = dailyRewardManager.claimTodayReward(currentSave)) {
            is DailyClaimResult.Claimed -> {
                audioManager.playDailyReward()
                if (result.reward.coins > 0) {
                    viewModelScope.launch {
                        delay(320L)
                        audioManager.playCoinCollect()
                    }
                }
                persistSave(result.updatedSave)
                _uiState.update {
                    it.copy(
                        canClaimDailyReward = false,
                        activeDailyRewardDay = dailyRewardManager.getActiveRewardDay(result.updatedSave.dailyRewardState),
                        dailyRewardBanner = "Claimed Day ${result.reward.day}: ${result.reward.title}!"
                    )
                }
            }
            is DailyClaimResult.AlreadyClaimedToday -> {
                _uiState.update {
                    it.copy(dailyRewardBanner = "Today's reward already claimed! Come back tomorrow for Day ${result.nextAvailableDay}.")
                }
            }
        }
    }

    private fun refreshDailyRewardState() {
        val dailyState = _uiState.value.saveData.dailyRewardState
        _uiState.update {
            it.copy(
                canClaimDailyReward = dailyRewardManager.canClaimToday(dailyState),
                activeDailyRewardDay = dailyRewardManager.getActiveRewardDay(dailyState)
            )
        }
    }

    fun toggleSound(enabled: Boolean) {
        audioManager.setSoundEnabled(enabled)
        if (enabled) audioManager.playButtonClick()
        persistSave(_uiState.value.saveData.copy(soundEnabled = enabled))
    }

    fun toggleMusic(enabled: Boolean) {
        audioManager.setMusicEnabled(enabled)
        persistSave(_uiState.value.saveData.copy(musicEnabled = enabled))
    }

    fun setMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        audioManager.setMusicVolume(clamped)
        persistSaveDebounced(_uiState.value.saveData.copy(musicVolume = clamped))
    }

    fun setSoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        audioManager.setSoundVolume(clamped)
        persistSaveDebounced(_uiState.value.saveData.copy(soundVolume = clamped))
    }

    fun previewSoundEffect() {
        audioManager.playCoinCollect()
    }

    fun toggleDiagnosticsConsent(enabled: Boolean) {
        persistSave(_uiState.value.saveData.copy(diagnosticsConsentGiven = enabled))
    }

    fun createManualBackup() {
        audioManager.playButtonClick()
        val snapshot = _uiState.value.saveData
        viewModelScope.launch(Dispatchers.IO) {
            val ok = saveManager.createManualBackup(snapshot)
            val hasBak = saveManager.hasBackupAvailable()
            _uiState.update {
                it.copy(
                    hasBackup = hasBak,
                    toastMessage = if (ok) "Backup snapshot saved securely!" else "Failed to create backup."
                )
            }
        }
    }

    fun restoreFromBackup() {
        audioManager.playButtonClick()
        viewModelScope.launch(Dispatchers.IO) {
            val restored = saveManager.restoreManualBackup()
            if (restored != null) {
                audioManager.configure(
                    soundEnabled = restored.soundEnabled,
                    musicEnabled = restored.musicEnabled,
                    musicVolume = restored.musicVolume,
                    soundVolume = restored.soundVolume
                )
                _uiState.update {
                    it.copy(
                        saveData = restored,
                        canClaimDailyReward = dailyRewardManager.canClaimToday(restored.dailyRewardState),
                        activeDailyRewardDay = dailyRewardManager.getActiveRewardDay(restored.dailyRewardState),
                        toastMessage = "Progress restored from backup (Level ${restored.unlockedLevel}, ${restored.totalCoins} coins)!"
                    )
                }
            } else {
                _uiState.update { it.copy(toastMessage = "No valid backup file found to restore.") }
            }
        }
    }

    fun checkForUpdatesManually() {
        audioManager.playButtonClick()
        checkForUpdatesInternal(showToast = true)
    }

    private fun checkForUpdatesSilently() {
        checkForUpdatesInternal(showToast = false)
    }

    private fun checkForUpdatesInternal(showToast: Boolean) {
        if (_uiState.value.isCheckingUpdates) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdates = true) }
            val save = _uiState.value.saveData
            val result = updateManager.checkForUpdates(
                currentAppVersion = BuildConfig.VERSION_NAME,
                currentContentVersion = save.currentContentVersion
            )
            val label = when (result) {
                is UpdateCheckResult.UpToDate ->
                    "Up to date (v${result.currentVersion}, Content v${result.contentVersion})"
                is UpdateCheckResult.OptionalUpdateAvailable ->
                    "Optional update v${result.manifest.version} available"
                is UpdateCheckResult.MandatoryUpdateRequired ->
                    "Mandatory update v${result.manifest.version} required"
                is UpdateCheckResult.ContentUpdateAvailable ->
                    "Monthly Content Pack v${result.manifest.contentVersion} ready"
                is UpdateCheckResult.ServerUnavailable ->
                    "Offline mode — v${BuildConfig.VERSION_NAME} active"
            }
            _uiState.update {
                it.copy(
                    isCheckingUpdates = false,
                    updateStatus = result,
                    lastUpdateCheckLabel = label,
                    toastMessage = if (showToast) label else it.toastMessage
                )
            }
        }
    }

    fun buildDiagnosticsReportText(): String {
        val state = _uiState.value
        return ErrorHandler.buildDiagnosticSummary(
            appVersion = state.appVersion,
            contentVersion = state.saveData.currentContentVersion,
            levelsValid = state.allLevelsValid
        )
    }

    private fun persistSave(updated: PlayerSaveData) {
        _uiState.update { it.copy(saveData = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            val saved = saveManager.save(updated)
            val hasBak = saveManager.hasBackupAvailable()
            _uiState.update {
                it.copy(
                    hasBackup = hasBak,
                    toastMessage = if (!saved) "Warning: could not persist save file." else it.toastMessage
                )
            }
        }
    }

    private fun persistSaveDebounced(updated: PlayerSaveData) {
        _uiState.update { it.copy(saveData = updated) }
        debouncedSaveJob?.cancel()
        debouncedSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(250L)
            val saved = saveManager.save(updated)
            val hasBak = saveManager.hasBackupAvailable()
            _uiState.update {
                it.copy(
                    hasBackup = hasBak,
                    toastMessage = if (!saved) "Warning: could not persist save file." else it.toastMessage
                )
            }
        }
    }

    private fun snapshotGrid(): List<List<CandyTile?>> {
        return internalGrid.map { row -> row.toList() }
    }

    private fun objectiveInstruction(objective: LevelObjective): String = when (objective) {
        is LevelObjective.CollectCandy ->
            "Objective: Collect ${objective.targetCount} ${objective.candyType.name.lowercase().replaceFirstChar { it.uppercase() }} candies"
        is LevelObjective.CreateSpecials ->
            "Objective: Create ${objective.targetCount} Special Candies"
    }
}
