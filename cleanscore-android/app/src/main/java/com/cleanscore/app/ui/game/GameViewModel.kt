package com.cleanscore.app.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cleanscore.app.data.CellState
import com.cleanscore.app.data.GameMode
import com.cleanscore.app.data.GameSession
import com.cleanscore.app.data.HeadToHeadRow
import com.cleanscore.app.data.PlayerEntry
import com.cleanscore.app.data.Repository
import com.cleanscore.app.data.ScoreEvent
import com.cleanscore.app.data.WinCondition
import com.cleanscore.app.data.isScored
import com.cleanscore.app.domain.Expression
import com.cleanscore.app.domain.GameLogic
import com.cleanscore.app.domain.Json
import com.cleanscore.app.domain.Standing
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class GameUiState(
    val loaded: Boolean = false,
    val game: GameSession? = null,
    val players: List<PlayerEntry> = emptyList(),
    val events: List<ScoreEvent> = emptyList(),
    val cells: Map<Pair<Long, Int>, ScoreEvent> = emptyMap(),
    val standings: List<Standing> = emptyList(),
    val totals: Map<Long, Int> = emptyMap(),
    val leaderId: Long? = null,
    val quickButtons: List<Int> = listOf(1, 2, 3),
) {
    val roundCount: Int
        get() = maxOf(game?.roundCount ?: 1, events.maxOfOrNull { it.roundNumber } ?: 1)
}

data class CellChange(val playerId: Long, val round: Int, val before: CellState?, val after: CellState?)

sealed interface UndoOp {
    data class Cells(val changes: List<CellChange>) : UndoOp
    data class FlipEvent(val event: ScoreEvent) : UndoOp
    data class Period(val from: Int, val to: Int) : UndoOp
}

data class MiniRivalry(val leaderName: String, val runnerUpName: String, val leaderWins: Int, val runnerUpWins: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModel(private val repo: Repository, val gameId: Long) : ViewModel() {

    val state: StateFlow<GameUiState> = combine(
        repo.observeGame(gameId),
        repo.observePlayers(gameId),
        repo.observeEvents(gameId),
    ) { game, players, events ->
        if (game == null) {
            GameUiState(loaded = true)
        } else {
            val standings = GameLogic.standings(game, players, events)
            GameUiState(
                loaded = true,
                game = game,
                players = players,
                events = events,
                cells = events.associateBy { it.playerId to it.roundNumber },
                standings = standings,
                totals = standings.associate { it.player.id to it.total },
                leaderId = GameLogic.leaderId(standings, events),
                quickButtons = Json.intList(game.quickButtonsJson).ifEmpty { listOf(1, 2, 3) },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GameUiState())

    /** Lifetime 1v1 record between the current leader and runner-up (shown in the tablet standings pane). */
    val miniRivalry: StateFlow<MiniRivalry?> = state
        .map { s -> s.standings.getOrNull(0)?.player to s.standings.getOrNull(1)?.player }
        .distinctUntilChanged { a, b -> a.first?.normalizedName == b.first?.normalizedName && a.second?.normalizedName == b.second?.normalizedName }
        .flatMapLatest { (a, b) ->
            if (a == null || b == null || a.normalizedName == b.normalizedName) {
                flowOf(null)
            } else {
                repo.observeHeadToHead(a.normalizedName, b.normalizedName).map { rows: List<HeadToHeadRow> ->
                    MiniRivalry(
                        a.displayName, b.displayName,
                        rows.count { (it.rankA ?: 99) < (it.rankB ?: 99) },
                        rows.count { (it.rankB ?: 99) < (it.rankA ?: 99) },
                    )
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---------------------------------------------------------------- keypad state

    private val _selectedCell = MutableStateFlow<Pair<Long, Int>?>(null)
    val selectedCell: StateFlow<Pair<Long, Int>?> = _selectedCell.asStateFlow()

    private val _tokens = MutableStateFlow<List<String>>(emptyList())
    val tokens: StateFlow<List<String>> = _tokens.asStateFlow()

    fun selectCell(playerId: Long, round: Int) {
        _selectedCell.value = playerId to round
        _tokens.value = Expression.parse(state.value.cells[playerId to round]?.expression)
    }

    fun closeKeypad() {
        _selectedCell.value = null
        _tokens.value = emptyList()
    }

    fun digit(d: Char) { _tokens.value = Expression.appendDigit(_tokens.value, d) }
    fun operator(op: String) { _tokens.value = Expression.appendOperator(_tokens.value, op) }
    fun backspace() { _tokens.value = Expression.backspace(_tokens.value) }
    fun clearEntry() { _tokens.value = emptyList() }
    fun quick(value: Int) { _tokens.value = Expression.appendQuick(_tokens.value, value) }

    /** Commits the current entry. When [advance] is true moves to the next player in the same round. */
    fun commitEntry(advance: Boolean) {
        val cell = _selectedCell.value ?: return
        val tokens = _tokens.value
        val players = state.value.players
        val idx = players.indexOfFirst { it.id == cell.first }
        val next = if (advance) players.getOrNull(idx + 1) else null
        if (next != null) selectCell(next.id, cell.second) else closeKeypad()
        launchMutation {
            val before = repo.getCell(gameId, cell.first, cell.second)
            val value = Expression.evaluate(tokens)
            val after = if (value == null) {
                before?.bid?.let { CellState(0, null, it) }
            } else {
                CellState(value, Expression.serialize(tokens), before?.bid)
            }
            if (before == after) return@launchMutation
            repo.setCell(gameId, cell.first, cell.second, after)
            pushUndo(UndoOp.Cells(listOf(CellChange(cell.first, cell.second, before, after))))
            checkAutoComplete()
        }
    }

    // ---------------------------------------------------------------- round sheet actions

    fun addRound() = launchMutation { repo.addRound(gameId) }

    /** Pins revealed secret bids to a fresh round (or the current one if it's still empty). */
    fun applyBids(bids: Map<Long, Int>) = launchMutation {
        val s = state.value
        val lastRound = s.roundCount
        val lastRoundUsed = s.events.any { it.roundNumber == lastRound }
        val round = if (lastRoundUsed) repo.addRound(gameId) else lastRound
        val changes = bids.map { (playerId, bid) ->
            val before = repo.getCell(gameId, playerId, round)
            val after = CellState(before?.delta ?: 0, before?.expression, bid)
            repo.setCell(gameId, playerId, round, after)
            CellChange(playerId, round, before, after)
        }
        pushUndo(UndoOp.Cells(changes))
    }

    // ---------------------------------------------------------------- flipboard actions

    fun flipPoint(playerId: Long, delta: Int) = launchMutation {
        val game = state.value.game ?: return@launchMutation
        val event = ScoreEvent(
            gameId = gameId,
            playerId = playerId,
            roundNumber = game.currentPeriod,
            delta = delta,
            expression = if (delta >= 0) "+$delta" else "$delta",
        )
        val id = repo.insertEvent(event)
        pushUndo(UndoOp.FlipEvent(event.copy(id = id)))
        checkAutoComplete()
    }

    fun setPeriod(period: Int) = launchMutation {
        val game = repo.getGame(gameId) ?: return@launchMutation
        val to = period.coerceIn(1, 99)
        if (to == game.currentPeriod) return@launchMutation
        repo.updateGame(game.copy(currentPeriod = to))
        pushUndo(UndoOp.Period(game.currentPeriod, to))
        if (game.winCondition == WinCondition.FIXED_ROUNDS) checkAutoComplete()
    }

    // ---------------------------------------------------------------- game clock (flipboard)

    private val _clockMs = MutableStateFlow(0L)
    val clockMs: StateFlow<Long> = _clockMs.asStateFlow()
    private val _clockRunning = MutableStateFlow(false)
    val clockRunning: StateFlow<Boolean> = _clockRunning.asStateFlow()
    private var clockJob: Job? = null

    init {
        viewModelScope.launch {
            val game = state.filterNotNull().first { it.loaded }.game
            _clockMs.value = game?.clockElapsedMs ?: 0L
        }
    }

    fun toggleClock() {
        if (_clockRunning.value) pauseClock() else startClock()
    }

    private fun startClock() {
        _clockRunning.value = true
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            var last = System.currentTimeMillis()
            while (true) {
                delay(200)
                val now = System.currentTimeMillis()
                _clockMs.value += now - last
                last = now
            }
        }
    }

    fun pauseClock() {
        _clockRunning.value = false
        clockJob?.cancel()
        persistClock()
    }

    fun resetClock() {
        pauseClock()
        _clockMs.value = 0
        persistClock()
    }

    private fun persistClock() {
        val ms = _clockMs.value
        viewModelScope.launch {
            withContext(NonCancellable) {
                repo.getGame(gameId)?.let { repo.updateGame(it.copy(clockElapsedMs = ms)) }
            }
        }
    }

    // ---------------------------------------------------------------- undo / redo

    private val undoStack = ArrayDeque<UndoOp>()
    private val redoStack = ArrayDeque<UndoOp>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun pushUndo(op: UndoOp) {
        undoStack.addLast(op)
        if (undoStack.size > 200) undoStack.removeFirst()
        redoStack.clear()
        syncUndoFlags()
    }

    private fun syncUndoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undo() = launchMutation {
        val op = undoStack.removeLastOrNull() ?: return@launchMutation
        apply(op, reverse = true)
        redoStack.addLast(op)
        syncUndoFlags()
    }

    fun redo() = launchMutation {
        val op = redoStack.removeLastOrNull() ?: return@launchMutation
        apply(op, reverse = false)
        undoStack.addLast(op)
        syncUndoFlags()
    }

    private suspend fun apply(op: UndoOp, reverse: Boolean) {
        when (op) {
            is UndoOp.Cells -> op.changes.forEach { c ->
                repo.setCell(gameId, c.playerId, c.round, if (reverse) c.before else c.after)
            }
            is UndoOp.FlipEvent -> if (reverse) repo.deleteEvent(gameId, op.event.id) else repo.insertEvent(op.event)
            is UndoOp.Period -> repo.getGame(gameId)?.let {
                repo.updateGame(it.copy(currentPeriod = if (reverse) op.from else op.to))
            }
        }
    }

    // ---------------------------------------------------------------- completion

    fun endGame() = launchMutation {
        pauseClock()
        repo.completeGame(gameId) // GameScreen observes isCompleted and moves to the podium.
    }

    private suspend fun checkAutoComplete() {
        val game = repo.getGame(gameId) ?: return
        if (game.isCompleted) return
        val players = repo.getPlayers(gameId)
        val events = repo.getEvents(gameId)
        if (GameLogic.isGameOver(game, players, events)) {
            if (game.mode == GameMode.SPORTS_FLIPBOARD) pauseClock()
            repo.completeGame(gameId)
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Serializes all writes so rapid taps can never interleave and corrupt undo history. */
    private val mutex = Mutex()

    private fun launchMutation(block: suspend () -> Unit) {
        viewModelScope.launch { mutex.withLock { block() } }
    }

    /** True when the round is fully scored (used to show a subtle "round complete" tick). */
    fun isRoundComplete(round: Int): Boolean {
        val s = state.value
        return s.players.isNotEmpty() && s.players.all { p -> s.cells[p.id to round]?.isScored == true }
    }

    override fun onCleared() {
        if (_clockRunning.value) {
            _clockRunning.value = false
            clockJob?.cancel()
        }
        super.onCleared()
    }
}
