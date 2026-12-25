package dev.boxscore.nfl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.boxscore.nfl.HomeState
import dev.boxscore.nfl.data.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** rbsdm.com's advanced stats start here, so earlier seasons are not offered. */
private const val FIRST_SEASON = 2020

@Composable
fun HomeScreen(state: HomeState, onSeason: (Int) -> Unit, onWeek: (Week) -> Unit, onRefresh: () -> Unit, onGame: (Game) -> Unit) {
    val board = state.board
    Column(Modifier.fillMaxSize().background(palette.page).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("NFL", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            if (board != null) SeasonMenu(board.season, state.latestSeason ?: board.season, onSeason)
            Spacer(Modifier.weight(1f))
            RefreshButton(state.loading, onRefresh)
        }
        if (board != null) WeekStrip(board.weeks, state.selection?.week ?: board.week, onWeek)
        HorizontalDivider(color = palette.line)
        // While another week loads, its predecessor's games would be misleading.
        val showing = board?.takeIf { state.selection == null || (it.week.type == state.selection.week.type && it.week.number == state.selection.week.number && it.season == state.selection.season) }
        when {
            showing == null && state.error != null -> Message(state.error, onRefresh)
            showing == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            showing.games.isEmpty() -> Message("No games scheduled this week yet.")
            else -> GameGrid(showing.games, state.error, onGame)
        }
    }
}

@Composable
fun RefreshButton(busy: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = !busy) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.muted)
        else Icon(Icons.Refresh, "Refresh")
    }
}

@Composable
private fun SeasonMenu(season: Int, latest: Int, onSeason: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) {
            Text("$season", fontSize = 18.sp, color = palette.muted)
            Icon(Icons.Down, "Choose season", tint = palette.muted)
        }
        DropdownMenu(open, { open = false }) {
            (latest downTo FIRST_SEASON).forEach { y ->
                DropdownMenuItem({ Text("$y", fontWeight = if (y == season) FontWeight.Bold else FontWeight.Normal) }, { open = false; onSeason(y) })
            }
        }
    }
}

@Composable
private fun WeekStrip(weeks: List<Week>, selected: Week, onWeek: (Week) -> Unit) {
    val index = weeks.indexOfFirst { it.type == selected.type && it.number == selected.number }
    val list = rememberLazyListState(maxOf(0, index - 1))
    LaunchedEffect(index, weeks.size) { if (index >= 0) list.animateScrollToItem(maxOf(0, index - 1)) }
    LazyRow(state = list, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(weeks) { i, w ->
            val on = i == index
            Box(
                Modifier.clip(CircleShape).background(if (on) palette.ink else palette.card)
                    .clickable(role = SemRole.Tab) { onWeek(w) }.heightIn(min = 40.dp).padding(horizontal = 16.dp),
                Alignment.Center,
            ) { Text(w.label, color = if (on) palette.page else palette.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("EEEE, MMMM d")
val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

@Composable
private fun GameGrid(games: List<Game>, error: String?, onGame: (Game) -> Unit) {
    val zone = ZoneId.systemDefault()
    val live = games.filter { it.state == GameState.LIVE }
    val byDay = games.filter { it.state != GameState.LIVE }.groupBy { it.kickoff.atZone(zone).toLocalDate() }
    LazyVerticalGrid(
        GridCells.Adaptive(320.dp),
        contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (error != null) item(span = { GridItemSpan(maxLineSpan) }) { Note("Couldn't refresh: $error. Showing the last scores loaded.") }
        section("Live", live, onGame)
        byDay.forEach { (day, list) -> section(day.format(dayFormat), list, onGame) }
    }
}

private fun LazyGridScope.section(title: String, games: List<Game>, onGame: (Game) -> Unit) {
    if (games.isEmpty()) return
    item(key = title, span = { GridItemSpan(maxLineSpan) }) {
        Text(title, Modifier.padding(start = 4.dp, top = 10.dp).semantics { heading() }, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
    items(games, key = { it.id }) { GameCard(it) { onGame(it) } }
}

@Composable
private fun GameCard(g: Game, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.card).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TeamLine(g.away, g.awayScore, g, g.awayScore ?: 0, g.homeScore ?: 0)
            TeamLine(g.home, g.homeScore, g, g.homeScore ?: 0, g.awayScore ?: 0)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.width(104.dp), horizontalAlignment = Alignment.End) {
            when (g.state) {
                GameState.PRE -> {
                    Text(if (g.timeTbd) "TBD" else g.kickoff.atZone(ZoneId.systemDefault()).format(timeFormat), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    g.odds?.let { Note(it.replace("  ·  ", "\n"), Modifier.padding(top = 2.dp), TextAlign.End) }
                }
                GameState.LIVE -> {
                    Text(g.statusText, color = palette.live, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.End)
                    g.situation?.let { Text(it, color = if (g.redZone) palette.live else palette.muted, fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.End) }
                }
                GameState.FINAL -> Text(g.statusText, color = palette.muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            if (g.state != GameState.FINAL) g.broadcast?.let { Note(it) }
        }
    }
}

@Composable
private fun TeamLine(t: Team, score: Int?, g: Game, mine: Int, theirs: Int) {
    val lost = g.state == GameState.FINAL && mine < theirs
    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(t, 28.dp)
        Spacer(Modifier.width(10.dp))
        Text(t.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (lost) palette.muted else palette.ink, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Note(t.record)
        if (g.possessionTeamId == t.id) Text("  ●", color = palette.live, fontSize = 9.sp)
        Spacer(Modifier.weight(1f))
        if (score != null) Text("$score", style = Numbers, fontSize = 20.sp, fontWeight = if (lost) FontWeight.Normal else FontWeight.Bold, color = if (lost) palette.muted else palette.ink)
    }
}
