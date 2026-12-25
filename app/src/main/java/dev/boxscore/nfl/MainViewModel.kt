package dev.boxscore.nfl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.boxscore.nfl.data.*
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Selection(val season: Int, val week: Week)

data class HomeState(
    /** Null means "whatever week is on now". */
    val selection: Selection? = null,
    val board: Scoreboard? = null,
    val latestSeason: Int? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

data class OpenGame(
    val game: Game,
    val summary: GameSummary? = null,
    val summaryError: String? = null,
    val advanced: Advanced? = null,
    val advancedLoaded: Boolean = false,
    val advancedError: String? = null,
    val refreshing: Boolean = true,
) {
    val state get() = summary?.state ?: game.state
}

class MainViewModel(private val repo: Repository) : ViewModel() {
    private val _home = MutableStateFlow(HomeState())
    val home = _home.asStateFlow()
    private val _open = MutableStateFlow<OpenGame?>(null)
    val open = _open.asStateFlow()

    fun selectWeek(week: Week) {
        val season = _home.value.board?.season ?: return
        _home.update { it.copy(selection = Selection(season, week), loading = true, error = null) }
    }

    fun selectSeason(season: Int) {
        val now = _home.value
        // Going back to the current season returns to the current week.
        val target = if (season == now.latestSeason) null else Selection(season, Week(2, 1, "Week 1"))
        if (season == now.board?.season) return
        _home.update { it.copy(selection = target, loading = true, error = null) }
    }

    fun reloadHome() { viewModelScope.launch { refreshHome() } }

    /** Loads the selected week and returns how long to wait before the next look. */
    suspend fun refreshHome(): Long {
        val sel = _home.value.selection
        _home.update { it.copy(loading = true) }
        try {
            val board = repo.scoreboard(sel?.season, sel?.week)
            _home.update {
                if (it.selection != sel) it
                else it.copy(board = board, latestSeason = if (sel == null) board.season else it.latestSeason, loading = false, error = null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _home.update { if (it.selection != sel) it else it.copy(loading = false, error = describe(e)) }
        }
        val games = _home.value.board?.games.orEmpty()
        return if (games.any(::isOnOrAboutToStart)) LIVE_MS else IDLE_MS
    }

    fun openGame(game: Game) { _open.value = OpenGame(game) }
    fun closeGame() { _open.value = null }
    fun reloadGame() { viewModelScope.launch { refreshGame() } }

    suspend fun refreshGame(): Long {
        val game = _open.value?.game ?: return IDLE_MS
        fun edit(change: (OpenGame) -> OpenGame) = _open.update { if (it?.game?.id == game.id) change(it) else it }
        edit { it.copy(refreshing = true) }
        // The two sources load side by side, so one being slow or down never hides the other.
        coroutineScope {
            async {
                try {
                    val s = repo.summary(game.id)
                    edit { it.copy(summary = s, summaryError = null) }
                } catch (e: CancellationException) { throw e } catch (e: Exception) { edit { it.copy(summaryError = describe(e)) } }
            }
            async {
                try {
                    // A game opened before kickoff may be under way by now, so go by the clock, not the old state.
                    val started = game.state != GameState.PRE || _open.value?.state != GameState.PRE || Instant.now() >= game.kickoff
                    val a = repo.advanced(if (started && game.state == GameState.PRE) game.copy(state = GameState.LIVE) else game)
                    edit { it.copy(advanced = a ?: it.advanced, advancedLoaded = true, advancedError = null) }
                } catch (e: CancellationException) { throw e } catch (e: Exception) { edit { it.copy(advancedLoaded = true, advancedError = describe(e)) } }
            }
        }
        edit { it.copy(refreshing = false) }
        val now = _open.value ?: return IDLE_MS
        return if (now.state == GameState.LIVE || (now.state == GameState.PRE && isOnOrAboutToStart(game))) LIVE_MS else IDLE_MS
    }

    private fun isOnOrAboutToStart(g: Game) = g.state == GameState.LIVE ||
        (g.state == GameState.PRE && Duration.between(Instant.now(), g.kickoff).toMinutes() in -240..5)

    private fun describe(e: Exception) = when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "No connection"
        is java.io.InterruptedIOException -> "Timed out"
        is java.io.IOException -> e.message ?: "Network error"
        else -> "The data came back in a form this app can't read"
    }

    companion object {
        const val LIVE_MS = 30_000L
        const val IDLE_MS = 5 * 60_000L
        fun factory(repo: Repository) = viewModelFactory { initializer { MainViewModel(repo) } }
    }
}

/** Runs [load] now and again after the delay it returns, only while the screen is showing. */
@Composable
fun PollWhileVisible(key: Any?, load: suspend () -> Long) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(key, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) delay(load()) }
    }
}
