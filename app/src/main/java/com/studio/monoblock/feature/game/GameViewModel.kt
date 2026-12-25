package com.studio.monoblock.feature.game

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studio.monoblock.core.audio.ComboAudioHapticsEngine
import com.studio.monoblock.core.data.LeaderboardEntry
import com.studio.monoblock.core.data.MonoblockDatabase
import com.studio.monoblock.core.data.PreferencesRepository
import com.studio.monoblock.core.data.SavedSession
import com.studio.monoblock.core.data.UserSettings
import com.studio.monoblock.core.designsystem.ColorblindMode
import com.studio.monoblock.core.designsystem.MonoblockPalettes
import com.studio.monoblock.core.designsystem.ThemeMode
import com.studio.monoblock.core.engine.BitboardEngine
import com.studio.monoblock.core.engine.GameMode
import com.studio.monoblock.core.engine.MoveRecord
import com.studio.monoblock.core.engine.PieceCatalog
import com.studio.monoblock.core.engine.PieceDef
import com.studio.monoblock.core.engine.ReplayCodec
import com.studio.monoblock.core.engine.ReplayVerifier
import com.studio.monoblock.core.engine.ViableTrayGenerator
import com.studio.monoblock.core.engine.Xoshiro256StarStar
import com.studio.monoblock.core.materials.ClearAxis
import com.studio.monoblock.core.materials.MaterialType
import com.studio.monoblock.feature.monetization.ReviveAdUiState
import com.studio.monoblock.feature.monetization.RewardedReviveCoordinator
import com.studio.monoblock.feature.widget.MonoblockWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClearAnimationRequest(
    val id: Long,
    val material: MaterialType,
    val cells: List<PendingClearCell>,
    val seed: Int
)

data class PendingClearCell(
    val row: Int,
    val col: Int,
    val styleIndex: Int,
    val axis: ClearAxis,
    val orderIndex: Int
)

data class FloatingCallout(
    val id: Long,
    val text: String,
    val subText: String?,
    val createdAtMs: Long
)

data class GameUiState(
    val mode: GameMode = GameMode.CLASSIC,
    val challengeDateUtc: String = MonoblockDatabase.todayUtcIso(),
    val dailySeedHex: String = Xoshiro256StarStar.dailySeedHex(MonoblockDatabase.todayUtcIso()),
    val boardMask: ULong = 0UL,
    val cellStyles: List<Int> = List(64) { 0 },
    val tray: List<PieceDef?> = listOf(null, null, null),
    val score: Int = 0,
    val classicBest: Int = 0,
    val scoreBeforeRevive: Int? = null,
    val comboStreak: Int = 0,
    val streakWindow: Int = 0,
    val maxCombo: Int = 0,
    val movesCount: Int = 0,
    val elapsedMs: Long = 0L,
    val isPaused: Boolean = false,
    val isGameOver: Boolean = false,
    val isDailyCompleted: Boolean = false,
    val reviveUsed: Boolean = false,
    val canOfferRevive: Boolean = false,
    val lastVerificationStatus: String? = null,
    val lastReplayHashShort: String? = null,
    val lastReplayBytes: Int = 0,
    val globalTopClassic: Int = 18420,
    val globalBestDailyMs: Long? = 64_200L,
    val clearAnimationEvent: ClearAnimationRequest? = null,
    val callout: FloatingCallout? = null,
    val settings: UserSettings = UserSettings(),
    val reviveAdState: ReviveAdUiState = ReviveAdUiState.Idle,
    val leaderboardClassic: List<LeaderboardEntry> = emptyList(),
    val leaderboardDaily: List<LeaderboardEntry> = emptyList(),
    val statusBanner: String? = null
)

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    val db = MonoblockDatabase(application)
    val prefs = PreferencesRepository(application)
    val audio = ComboAudioHapticsEngine(application)
    private val reviveCoordinator = RewardedReviveCoordinator()
    private val trayGenerator = ViableTrayGenerator()

    private var rng: Xoshiro256StarStar = Xoshiro256StarStar.fromSeed(System.nanoTime())
    private var initialRngSnapshot: LongArray = rng.snapshot()
    private var cellStylesArray = ByteArray(64)
    private var replayMoves = mutableListOf<MoveRecord>()
    private var animIdCounter = 0L
    private var calloutIdCounter = 0L

    private var timerJob: Job? = null
    private var dailyTimerBaseRealtime = 0L
    private var accumulatedDailyMs = 0L
    private var lastMoveRealtimeMs = 0L

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    init {
        audio.initializeAsync()

        viewModelScope.launch {
            prefs.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            reviveCoordinator.adState.collect { adState ->
                _uiState.update { it.copy(reviveAdState = adState) }
            }
        }

        refreshLeaderboards()
        loadOrStartMode(GameMode.CLASSIC)
    }

    fun switchMode(mode: GameMode) {
        if (_uiState.value.mode == mode) return
        persistCurrentSession()
        stopDailyTimer()
        loadOrStartMode(mode)
    }

    fun startModeFromIntent(mode: GameMode) {
        if (_uiState.value.mode != mode) {
            persistCurrentSession()
            stopDailyTimer()
            loadOrStartMode(mode)
        }
    }

    private fun loadOrStartMode(mode: GameMode) {
        val today = MonoblockDatabase.todayUtcIso()
        val saved = db.loadSession(mode)
        val validDailySaved = mode == GameMode.CLASSIC || (saved != null && saved.challengeDateUtc == today)
        if (saved != null && validDailySaved) {
            restoreSession(saved)
        } else {
            startNewGame(mode, rotateMaterialIfEnabled = false)
        }
    }

    private fun restoreSession(s: SavedSession) {
        rng = Xoshiro256StarStar.fromSnapshot(s.rngSnapshot)
        initialRngSnapshot = s.initialRngSnapshot.copyOf()
        cellStylesArray = s.cellStyles.copyOf(64)
        replayMoves = if (s.replayBytes.isNotEmpty() && s.replayBytes.size % 2 == 0) {
            ReplayCodec.decode(s.replayBytes).toMutableList()
        } else {
            mutableListOf()
        }
        val trayList = s.trayPieceIds.map { id -> if (id >= 0) PieceCatalog.BY_ID[id] else null }
        val gameOver = trayList.filterNotNull().isNotEmpty() && !BitboardEngine.hasAnyValidMove(s.boardMask, trayList.filterNotNull())
        val dailyDone = s.mode == GameMode.DAILY && s.score >= GameMode.DAILY.dailyTargetScore
        accumulatedDailyMs = s.elapsedMs
        lastMoveRealtimeMs = SystemClock.elapsedRealtime()

        val classicBest = db.getClassicBest()
        val settings = prefs.settings.value
        val canRevive = reviveCoordinator.canOfferRevive(
            isDailyMode = s.mode == GameMode.DAILY,
            alreadyRevivedInRun = s.reviveUsed,
            isAdFreeUser = settings.isAdFree,
            nowMs = SystemClock.elapsedRealtime()
        )

        _uiState.update {
            it.copy(
                mode = s.mode,
                challengeDateUtc = s.challengeDateUtc,
                dailySeedHex = Xoshiro256StarStar.dailySeedHex(s.challengeDateUtc),
                boardMask = s.boardMask,
                cellStyles = cellStylesArray.map { b -> b.toInt() },
                tray = trayList,
                score = s.score,
                classicBest = classicBest,
                scoreBeforeRevive = s.scoreBeforeRevive,
                comboStreak = s.comboStreak,
                streakWindow = s.streakWindow,
                maxCombo = s.maxCombo,
                movesCount = s.movesCount,
                elapsedMs = s.elapsedMs,
                isPaused = s.mode == GameMode.DAILY && !dailyDone && !gameOver,
                isGameOver = gameOver && !dailyDone,
                isDailyCompleted = dailyDone,
                reviveUsed = s.reviveUsed,
                canOfferRevive = canRevive && gameOver,
                clearAnimationEvent = null,
                callout = null,
                statusBanner = null
            )
        }
        refreshLeaderboards()
    }

    fun startNewGame(mode: GameMode = _uiState.value.mode, rotateMaterialIfEnabled: Boolean = true) {
        stopDailyTimer()
        if (rotateMaterialIfEnabled && prefs.settings.value.rotateMaterialPerGame) {
            val entries = MaterialType.entries
            val nextIdx = (entries.indexOf(prefs.settings.value.material) + 1) % entries.size
            prefs.update { it.copy(material = entries[nextIdx]) }
        }

        val today = MonoblockDatabase.todayUtcIso()
        rng = if (mode == GameMode.DAILY) {
            Xoshiro256StarStar.fromDailyDate(today)
        } else {
            Xoshiro256StarStar.fromSeed(System.nanoTime() xor System.currentTimeMillis())
        }
        initialRngSnapshot = rng.snapshot()
        val initialBoard = if (mode == GameMode.DAILY) {
            BitboardEngine.dailyInitialBoardMask()
        } else {
            0UL
        }
        cellStylesArray = ByteArray(64)
        if (mode == GameMode.DAILY) {
            for (r in 0..7) for (c in 0..7) {
                if (BitboardEngine.isCellOccupied(initialBoard, r, c)) {
                    cellStylesArray[BitboardEngine.cellIndex(r, c)] = 6.toByte()
                }
            }
        }
        replayMoves.clear()
        accumulatedDailyMs = 0L
        dailyTimerBaseRealtime = SystemClock.elapsedRealtime()
        lastMoveRealtimeMs = dailyTimerBaseRealtime

        val tray = trayGenerator.nextTray(initialBoard, rng, isFirstTurn = true)
        val classicBest = db.getClassicBest()

        _uiState.update {
            it.copy(
                mode = mode,
                challengeDateUtc = today,
                dailySeedHex = Xoshiro256StarStar.dailySeedHex(today),
                boardMask = initialBoard,
                cellStyles = cellStylesArray.map { b -> b.toInt() },
                tray = tray,
                score = 0,
                classicBest = classicBest,
                scoreBeforeRevive = null,
                comboStreak = 0,
                streakWindow = 0,
                maxCombo = 0,
                movesCount = 0,
                elapsedMs = 0L,
                isPaused = false,
                isGameOver = false,
                isDailyCompleted = false,
                reviveUsed = false,
                canOfferRevive = false,
                lastVerificationStatus = null,
                lastReplayHashShort = null,
                lastReplayBytes = 0,
                clearAnimationEvent = null,
                callout = null,
                statusBanner = null
            )
        }

        if (mode == GameMode.DAILY) startDailyTimer()
        persistCurrentSession()
        refreshLeaderboards()
    }

    fun onHoverCell(row: Int, col: Int) {
        audio.onHoverCellChanged(row, col, prefs.settings.value.hapticsEnabled)
    }

    fun onDragEnded() {
        audio.resetHover()
    }

    fun tryPlacePiece(slot: Int, row: Int, col: Int): Boolean {
        val state = _uiState.value
        if (state.isGameOver || state.isDailyCompleted || state.isPaused) return false
        if (slot !in 0..2) return false
        val piece = state.tray.getOrNull(slot) ?: return false
        if (!BitboardEngine.canPlace(state.boardMask, piece, row, col)) return false

        val nowRt = SystemClock.elapsedRealtime()
        val deltaTenths = ((nowRt - lastMoveRealtimeMs) / 100L).toInt().coerceIn(0, 255)
        lastMoveRealtimeMs = nowRt
        replayMoves.add(MoveRecord(slot, row, col, deltaTenths))

        // Snapshot estilos antes de limpiar para la animación del material
        val preClearStyles = cellStylesArray.copyOf()
        for ((dr, dc) in piece.cells) {
            preClearStyles[BitboardEngine.cellIndex(row + dr, col + dc)] = piece.styleIndex.toByte()
        }

        val outcome = BitboardEngine.applyPlacement(
            boardMask = state.boardMask,
            piece = piece,
            row = row,
            col = col,
            currentCombo = state.comboStreak,
            currentStreakWindow = state.streakWindow
        )

        // Actualizar matriz de estilos persistida
        for (i in 0 until 64) {
            val isCleared = (outcome.clearedMask and (1UL shl i)) != 0UL
            if (isCleared) {
                cellStylesArray[i] = 0
            } else {
                cellStylesArray[i] = preClearStyles[i]
            }
        }

        // Construir evento de animación dependiente del material
        val activeMaterial = prefs.settings.value.material
        var clearAnim: ClearAnimationRequest? = null
        if (outcome.clearedLinesCount > 0) {
            val cellsToAnimate = mutableListOf<PendingClearCell>()
            for (r in 0..7) {
                for (c in 0..7) {
                    val rowHit = (outcome.clearedRowsMask and (1 shl r)) != 0
                    val colHit = (outcome.clearedColsMask and (1 shl c)) != 0
                    if (rowHit || colHit) {
                        val axis = when {
                            rowHit && colHit -> ClearAxis.BOTH
                            colHit -> ClearAxis.VERTICAL
                            else -> ClearAxis.HORIZONTAL
                        }
                        val order = if (axis == ClearAxis.VERTICAL) r else c
                        val idx = BitboardEngine.cellIndex(r, c)
                        cellsToAnimate.add(
                            PendingClearCell(
                                row = r,
                                col = c,
                                styleIndex = preClearStyles[idx].toInt(),
                                axis = axis,
                                orderIndex = order
                            )
                        )
                    }
                }
            }
            animIdCounter++
            clearAnim = ClearAnimationRequest(
                id = animIdCounter,
                material = activeMaterial,
                cells = cellsToAnimate,
                seed = (animIdCounter * 131 + outcome.clearedLinesCount * 17).toInt()
            )
            audio.onClearLines(
                material = activeMaterial,
                comboStreak = outcome.newComboStreak,
                linesCleared = outcome.clearedLinesCount,
                soundEnabled = prefs.settings.value.soundEnabled,
                hapticsEnabled = prefs.settings.value.hapticsEnabled
            )
        } else {
            audio.onPiecePlaced(
                soundEnabled = prefs.settings.value.soundEnabled,
                hapticsEnabled = prefs.settings.value.hapticsEnabled
            )
        }

        val newScore = state.score + outcome.pointsAwarded
        val newMaxCombo = maxOf(state.maxCombo, outcome.newComboStreak)
        val newMoves = state.movesCount + 1

        // Reponer bandeja solo cuando se han colocado las 3 piezas
        val updatedTray = state.tray.toMutableList()
        updatedTray[slot] = null
        val finalTray: List<PieceDef?> = if (updatedTray.all { it == null }) {
            trayGenerator.nextTray(outcome.newBoardMask, rng, isFirstTurn = false)
        } else {
            updatedTray
        }

        var newBest = state.classicBest
        if (state.mode == GameMode.CLASSIC && newScore > newBest) {
            newBest = newScore
            db.updateClassicBestIfHigher(newBest)
        }

        val currentElapsed = if (state.mode == GameMode.DAILY) {
            accumulatedDailyMs + (nowRt - dailyTimerBaseRealtime)
        } else {
            state.elapsedMs
        }

        val dailyCompleted = state.mode == GameMode.DAILY && newScore >= GameMode.DAILY.dailyTargetScore
        val remainingPieces = finalTray.filterNotNull()
        val gameOver = !dailyCompleted && remainingPieces.isNotEmpty() &&
            !BitboardEngine.hasAnyValidMove(outcome.newBoardMask, remainingPieces)

        val callout = when {
            outcome.isAllClear -> FloatingCallout(++calloutIdCounter, "ALL CLEAR! +${outcome.pointsAwarded}", "Racha x${"%.2f".format(outcome.comboMultiplier)}", nowRt)
            outcome.clearedLinesCount >= 2 -> FloatingCallout(++calloutIdCounter, "${outcome.clearedLinesCount} LÍNEAS +${outcome.pointsAwarded}", if (outcome.newComboStreak > 1) "Combo ${outcome.newComboStreak}" else null, nowRt)
            outcome.clearedLinesCount == 1 -> FloatingCallout(++calloutIdCounter, "+${outcome.pointsAwarded}", if (outcome.newComboStreak > 1) "Combo ${outcome.newComboStreak} · x${"%.2f".format(outcome.comboMultiplier)}" else null, nowRt)
            else -> null
        }

        val canRevive = reviveCoordinator.canOfferRevive(
            isDailyMode = state.mode == GameMode.DAILY,
            alreadyRevivedInRun = state.reviveUsed,
            isAdFreeUser = prefs.settings.value.isAdFree,
            nowMs = nowRt
        )

        var verifyStatus = state.lastVerificationStatus
        var replayHashShort = state.lastReplayHashShort
        var replaySize = state.lastReplayBytes

        if (dailyCompleted) {
            stopDailyTimer()
            accumulatedDailyMs = currentElapsed
            val vr = verifyAndSubmitScore(
                mode = GameMode.DAILY,
                dateUtc = state.challengeDateUtc,
                initialBoard = BitboardEngine.dailyInitialBoardMask(),
                claimedScore = newScore,
                elapsedMs = currentElapsed,
                maxCombo = newMaxCombo
            )
            verifyStatus = if (vr.valid) "Verificado por motor determinista" else vr.reason
            replayHashShort = vr.sha256Hex.take(12)
            replaySize = vr.replayBytesCount
            audio.onVictory(prefs.settings.value.soundEnabled, prefs.settings.value.hapticsEnabled)
            MonoblockWidgetProvider.refreshAll(app)
        } else if (gameOver) {
            stopDailyTimer()
            if (state.mode == GameMode.CLASSIC && !state.reviveUsed && newScore > 0) {
                val vr = verifyAndSubmitScore(
                    mode = GameMode.CLASSIC,
                    dateUtc = "global",
                    initialBoard = 0UL,
                    claimedScore = newScore,
                    elapsedMs = currentElapsed,
                    maxCombo = newMaxCombo
                )
                verifyStatus = if (vr.valid) "Verificado por motor determinista" else vr.reason
                replayHashShort = vr.sha256Hex.take(12)
                replaySize = vr.replayBytesCount
            }
            audio.onGameOver(prefs.settings.value.soundEnabled, prefs.settings.value.hapticsEnabled)
            MonoblockWidgetProvider.refreshAll(app)
        }

        _uiState.update {
            it.copy(
                boardMask = outcome.newBoardMask,
                cellStyles = cellStylesArray.map { b -> b.toInt() },
                tray = finalTray,
                score = newScore,
                classicBest = newBest,
                comboStreak = outcome.newComboStreak,
                streakWindow = outcome.newStreakWindow,
                maxCombo = newMaxCombo,
                movesCount = newMoves,
                elapsedMs = currentElapsed,
                isGameOver = gameOver,
                isDailyCompleted = dailyCompleted,
                canOfferRevive = gameOver && canRevive,
                lastVerificationStatus = verifyStatus,
                lastReplayHashShort = replayHashShort,
                lastReplayBytes = replaySize,
                clearAnimationEvent = clearAnim ?: it.clearAnimationEvent,
                callout = callout ?: it.callout
            )
        }

        persistCurrentSession()
        if (dailyCompleted || gameOver) refreshLeaderboards()
        return true
    }

    private fun verifyAndSubmitScore(
        mode: GameMode,
        dateUtc: String,
        initialBoard: ULong,
        claimedScore: Int,
        elapsedMs: Long,
        maxCombo: Int
    ): com.studio.monoblock.core.engine.VerificationResult {
        val result = ReplayVerifier.verify(
            rngInitial = Xoshiro256StarStar.fromSnapshot(initialRngSnapshot),
            initialBoardMask = initialBoard,
            moves = replayMoves,
            claimedScore = claimedScore
        )
        if (result.valid) {
            db.recordLeaderboardEntry(
                LeaderboardEntry(
                    id = 0,
                    mode = mode,
                    challengeDateUtc = dateUtc,
                    alias = prefs.settings.value.playerAlias,
                    score = claimedScore,
                    elapsedMs = elapsedMs,
                    movesCount = result.moveCount,
                    maxCombo = maxCombo,
                    replaySha256 = result.sha256Hex,
                    verified = true,
                    isCurrentUser = true,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        return result
    }

    fun requestRewardedRevive() {
        val state = _uiState.value
        if (!state.isGameOver || !state.canOfferRevive) return
        reviveCoordinator.startRevive(
            scope = viewModelScope,
            isAdFreeUser = prefs.settings.value.isAdFree,
            nowMs = SystemClock.elapsedRealtime(),
            onGranted = { executeReviveGrant() }
        )
    }

    fun claimTestReviveReward() {
        reviveCoordinator.claimReward(SystemClock.elapsedRealtime()) {
            executeReviveGrant()
        }
    }

    fun cancelTestReviveAd() {
        reviveCoordinator.dismissWithoutReward()
    }

    private fun executeReviveGrant() {
        val state = _uiState.value
        if (state.mode != GameMode.CLASSIC || state.reviveUsed) return

        // Sellar el puntaje competitivo antes del revive
        val sealedScore = state.scoreBeforeRevive ?: state.score
        val preStyles = cellStylesArray.copyOf()
        val reviveClear = BitboardEngine.clearCenter4x4(state.boardMask)

        for ((r, c) in reviveClear.clearedCells) {
            cellStylesArray[BitboardEngine.cellIndex(r, c)] = 0
        }

        val activeMaterial = prefs.settings.value.material
        val animCells = reviveClear.clearedCells.mapIndexed { idx, (r, c) ->
            PendingClearCell(
                row = r,
                col = c,
                styleIndex = preStyles[BitboardEngine.cellIndex(r, c)].toInt(),
                axis = ClearAxis.HORIZONTAL,
                orderIndex = idx % 4
            )
        }
        val anim = if (animCells.isNotEmpty()) {
            animIdCounter++
            ClearAnimationRequest(animIdCounter, activeMaterial, animCells, animIdCounter.toInt())
        } else null

        val newTray = trayGenerator.nextTray(reviveClear.newBoardMask, rng, isFirstTurn = true)
        audio.onClearLines(
            material = activeMaterial,
            comboStreak = 3,
            linesCleared = 2,
            soundEnabled = prefs.settings.value.soundEnabled,
            hapticsEnabled = prefs.settings.value.hapticsEnabled
        )

        _uiState.update {
            it.copy(
                boardMask = reviveClear.newBoardMask,
                cellStyles = cellStylesArray.map { b -> b.toInt() },
                tray = newTray,
                scoreBeforeRevive = sealedScore,
                isGameOver = false,
                reviveUsed = true,
                canOfferRevive = false,
                clearAnimationEvent = anim,
                statusBanner = "Revive activado · Puntaje oficial sellado en $sealedScore"
            )
        }
        persistCurrentSession()
    }

    /** Demostración instantánea de la animación del material activo desde Ajustes. */
    fun previewMaterialAnimation(material: MaterialType) {
        prefs.update { it.copy(material = material) }
        val demoCells = (0..7).map { c ->
            PendingClearCell(
                row = 3,
                col = c,
                styleIndex = c % 7,
                axis = ClearAxis.HORIZONTAL,
                orderIndex = c
            )
        }
        animIdCounter++
        _uiState.update {
            it.copy(
                clearAnimationEvent = ClearAnimationRequest(
                    id = animIdCounter,
                    material = material,
                    cells = demoCells,
                    seed = animIdCounter.toInt()
                )
            )
        }
        audio.onClearLines(
            material = material,
            comboStreak = (animIdCounter % 6).toInt() + 1,
            linesCleared = 2,
            soundEnabled = prefs.settings.value.soundEnabled,
            hapticsEnabled = prefs.settings.value.hapticsEnabled
        )
    }

    fun toggleTheme() {
        prefs.update {
            it.copy(themeMode = if (it.themeMode == ThemeMode.PAPER) ThemeMode.OBSIDIAN else ThemeMode.PAPER)
        }
    }

    fun setMaterial(material: MaterialType) {
        prefs.update { it.copy(material = material) }
    }

    fun setColorblindMode(mode: ColorblindMode) {
        prefs.update { it.copy(colorblindMode = mode) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs.update { it.copy(soundEnabled = enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.update { it.copy(hapticsEnabled = enabled) }
    }

    fun setRotateMaterial(enabled: Boolean) {
        prefs.update { it.copy(rotateMaterialPerGame = enabled) }
    }

    fun setAdFree(enabled: Boolean) {
        prefs.update { it.copy(isAdFree = enabled) }
    }

    fun setShowFps(enabled: Boolean) {
        prefs.update { it.copy(showFpsOverlay = enabled) }
    }

    fun setAlias(raw: String) {
        val clean = raw.trim().replace(Regex("[^A-Za-z0-9_]"), "").take(20)
        if (clean.length >= 3) {
            prefs.update { it.copy(playerAlias = clean) }
        }
    }

    fun deleteAllUserData() {
        db.deleteUserData()
        prefs.clearAll()
        refreshLeaderboards()
        startNewGame(GameMode.CLASSIC, rotateMaterialIfEnabled = false)
        MonoblockWidgetProvider.refreshAll(app)
    }

    fun togglePause() {
        val state = _uiState.value
        if (state.isGameOver || state.isDailyCompleted) return
        if (state.isPaused) {
            _uiState.update { it.copy(isPaused = false) }
            if (state.mode == GameMode.DAILY) startDailyTimer()
        } else {
            stopDailyTimer()
            _uiState.update { it.copy(isPaused = true) }
            persistCurrentSession()
        }
    }

    fun onAppPaused() {
        val state = _uiState.value
        if (state.mode == GameMode.DAILY && !state.isDailyCompleted && !state.isGameOver) {
            stopDailyTimer()
            _uiState.update { it.copy(isPaused = true, elapsedMs = accumulatedDailyMs) }
        }
        persistCurrentSession()
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun startDailyTimer() {
        timerJob?.cancel()
        dailyTimerBaseRealtime = SystemClock.elapsedRealtime()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(100L)
                val now = SystemClock.elapsedRealtime()
                _uiState.update { it.copy(elapsedMs = accumulatedDailyMs + (now - dailyTimerBaseRealtime)) }
            }
        }
    }

    private fun stopDailyTimer() {
        if (timerJob != null) {
            accumulatedDailyMs += (SystemClock.elapsedRealtime() - dailyTimerBaseRealtime).coerceAtLeast(0L)
            timerJob?.cancel()
            timerJob = null
        }
    }

    private fun persistCurrentSession() {
        val s = _uiState.value
        if (s.tray.isEmpty()) return
        val session = SavedSession(
            mode = s.mode,
            boardMask = s.boardMask,
            cellStyles = cellStylesArray.copyOf(),
            trayPieceIds = s.tray.map { it?.id ?: -1 }.toIntArray(),
            rngSnapshot = rng.snapshot(),
            initialRngSnapshot = initialRngSnapshot.copyOf(),
            score = s.score,
            scoreBeforeRevive = s.scoreBeforeRevive,
            comboStreak = s.comboStreak,
            streakWindow = s.streakWindow,
            maxCombo = s.maxCombo,
            movesCount = s.movesCount,
            elapsedMs = if (s.mode == GameMode.DAILY && timerJob != null) {
                accumulatedDailyMs + (SystemClock.elapsedRealtime() - dailyTimerBaseRealtime)
            } else {
                s.elapsedMs
            },
            reviveUsed = s.reviveUsed,
            challengeDateUtc = s.challengeDateUtc,
            replayBytes = ReplayCodec.encode(replayMoves),
            updatedAtMs = System.currentTimeMillis()
        )
        db.saveSession(session)
    }

    fun refreshLeaderboards() {
        val today = MonoblockDatabase.todayUtcIso()
        val classic = db.getLeaderboard(GameMode.CLASSIC)
        val daily = db.getLeaderboard(GameMode.DAILY, today)
        _uiState.update {
            it.copy(
                leaderboardClassic = classic,
                leaderboardDaily = daily,
                globalTopClassic = classic.maxOfOrNull { e -> e.score } ?: 0,
                globalBestDailyMs = daily.minOfOrNull { e -> e.elapsedMs }
            )
        }
    }

    override fun onCleared() {
        stopDailyTimer()
        persistCurrentSession()
        audio.release()
        db.close()
        super.onCleared()
    }
}
