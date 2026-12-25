package dev.boxscore.nfl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.boxscore.nfl.OpenGame
import dev.boxscore.nfl.data.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val tabs = listOf("Game", "Box Score", "Advanced", "Drives")

@Composable
fun GameScreen(state: OpenGame, onBack: () -> Unit, onRefresh: () -> Unit, initialTab: Int = 0) {
    val pager = rememberPagerState(initialTab) { tabs.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(palette.page).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Back, "Back to games") }
            Box(Modifier.weight(1f), Alignment.Center) { ScorePill(state) }
            RefreshButton(state.refreshing, onRefresh)
        }
        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, t ->
                val on = pager.currentPage == i
                Column(
                    Modifier.weight(1f).selectable(on, role = SemRole.Tab) { scope.launch { pager.animateScrollToPage(i) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(t, Modifier.padding(vertical = 12.dp), fontSize = 15.sp, maxLines = 1,
                        color = if (on) palette.ink else palette.muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    Box(Modifier.fillMaxWidth(0.86f).height(3.dp).background(if (on) palette.ink else Color.Transparent, CircleShape))
                }
            }
        }
        HorizontalDivider(color = palette.line)
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { page ->
            when (page) {
                0 -> GameTab(state, onRefresh)
                1 -> BoxTab(state, onRefresh)
                2 -> AdvancedTab(state, onRefresh)
                else -> DrivesTab(state, onRefresh)
            }
        }
    }
}

@Composable
private fun ScorePill(state: OpenGame) {
    val g = state.game
    val s = state.summary
    val away = s?.awayScore ?: g.awayScore
    val home = s?.homeScore ?: g.homeScore
    val status = s?.statusText ?: g.statusText
    val live = state.state == GameState.LIVE
    Row(
        Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(pillShade(g.away.color), pillShade(g.home.color)))).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Logo(g.away, 30.dp, onDark = true)
        if (away != null) Text("$away", color = Color.White, style = Numbers, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        val middle = if (state.state == GameState.PRE) if (g.timeTbd) "TBD" else g.kickoff.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE h:mm a")) else status
        Text(middle, color = Color.White.copy(alpha = if (live) 1f else 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (home != null) Text("$home", color = Color.White, style = Numbers, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Logo(g.home, 30.dp, onDark = true)
    }
}

/** Cards in one column on a phone, or side by side when there is room (unfolded, tablet, landscape). */
@Composable
fun CardGrid(content: LazyStaggeredGridScope.() -> Unit) {
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(330.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, 10.dp, 12.dp, 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp, content = content,
    )
}

// ---- Game ----

@Composable
private fun GameTab(state: OpenGame, onRefresh: () -> Unit) {
    val g = state.game
    val s = state.summary ?: return Waiting(state.summaryError, onRefresh)
    val colors = palette.teamColors(g.away, g.home)
    val wp = state.advanced?.winProb?.takeIf { it.size > 1 } ?: s.winProb
    CardGrid {
        if (s.situation != null || s.lastPlay != null) item(key = "now") {
            Card(null) {
                s.situation?.let { Text(it, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                s.lastPlay?.let { Note("Last play: $it", Modifier.padding(top = 4.dp)) }
            }
        }
        if (s.awayLine.isNotEmpty()) item(key = "line") { Card(null) { LineScore(g, s) } }
        if (s.state != GameState.PRE && wp.size > 1) item(key = "wp") { Card("Win Probability") { WinProbChart(wp, g, colors) } }
        if (s.scoring.isNotEmpty()) item(key = "scoring") {
            Card("Scoring") {
                s.scoring.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = palette.line)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Logo(if (p.teamId == g.away.id) g.away else g.home, 24.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(p.text, fontSize = 14.sp, lineHeight = 18.sp)
                            Note("${periodName(p.period)} ${p.clock}")
                        }
                        Text("${p.away}–${p.home}", style = Numbers, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (s.teamStats.isNotEmpty()) item(key = "stats") {
            Card(if (s.teamStatsAreSeason) "Season Averages" else "Team Stats") {
                TeamsHeader(g.away, g.home)
                s.teamStats.forEach { t ->
                    val (better, share) = basicCompare(t)
                    CompareLine(t.label, t.away, t.home, better, share, colors)
                }
            }
        }
        if (s.leaders.any { it.away != null || it.home != null }) item(key = "leaders") {
            Card(if (s.teamStatsAreSeason) "Season Leaders" else "Leaders") {
                TeamsHeader(g.away, g.home)
                s.leaders.forEach { l ->
                    Text(l.label, Modifier.fillMaxWidth().padding(top = 8.dp), color = palette.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Row {
                        LeaderCell(l.away, Modifier.weight(1f), Alignment.Start)
                        LeaderCell(l.home, Modifier.weight(1f), Alignment.End)
                    }
                }
            }
        }
        item(key = "info") {
            Card("Game Info") {
                val zone = ZoneId.systemDefault()
                Info("Kickoff", g.kickoff.atZone(zone).format(DateTimeFormatter.ofPattern(if (g.timeTbd) "EEE, MMM d, yyyy" else "EEE, MMM d, yyyy  h:mm a")))
                s.venue?.let { Info("Stadium", it) }
                g.broadcast?.let { Info("TV", it) }
                (s.odds ?: g.odds)?.let { Info("Line", it) }
                s.attendance?.let { Info("Attendance", "%,d".format(it)) }
                Info("Records", "${g.away.abbr} ${g.away.record}  ·  ${g.home.abbr} ${g.home.record}")
            }
        }
        refreshNote(state.summaryError)
    }
}

/** Compares by leading number; "6-17" style pairs compare as rates and clock times as seconds. */
internal fun basicCompare(t: TeamStat): Pair<Better, Float?> {
    val rate = t.label in setOf("3rd Down", "4th Down", "Red Zone TDs", "Comp/Att")
    fun value(s: String): Double? {
        val parts = s.split('-', '/', ':')
        val a = parts[0].replace(",", "").toDoubleOrNull() ?: return null
        val b = parts.getOrNull(1)?.toDoubleOrNull() ?: return a
        return when {
            ':' in s -> a * 60 + b
            rate -> if (b > 0) a / b else 0.0
            else -> a
        }
    }
    val a = value(t.away)
    val h = value(t.home)
    if (a == null || h == null) return Better.NEITHER to null
    val better = when { a == h -> Better.NEITHER; (a > h) != t.lowerIsBetter -> Better.AWAY; else -> Better.HOME }
    return better to if (a >= 0 && h >= 0 && a + h > 0) (a / (a + h)).toFloat() else null
}

@Composable
private fun LineScore(g: Game, s: GameSummary) {
    val periods = maxOf(4, s.awayLine.size, s.homeLine.size)
    val cols = (1..periods).map { Column2(if (it <= 4) "$it" else periodName(it), 34.dp) } + Column2("T", 42.dp)
    fun row(t: Team, line: List<String>, total: Int?) =
        DataRow(t.abbr, (0 until periods).map { Cell(line.getOrNull(it) ?: "") } + Cell("${total ?: ""}", bold = true), logo = t)
    StatGrid("", cols, listOf(row(g.away, s.awayLine, s.awayScore), row(g.home, s.homeLine, s.homeScore)), nameWidth = 80.dp)
}

@Composable
private fun LeaderCell(l: Leader?, modifier: Modifier, align: Alignment.Horizontal) {
    Column(modifier, horizontalAlignment = align) {
        Text(l?.name ?: "—", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(l?.line.orEmpty(), color = palette.muted, fontSize = 12.sp, lineHeight = 15.sp, textAlign = if (align == Alignment.End) TextAlign.End else TextAlign.Start)
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.width(92.dp), color = palette.muted, fontSize = 14.sp)
        Text(value, Modifier.weight(1f), fontSize = 14.sp)
    }
}

// ---- Box score ----

private data class BoxSpec(val key: String, val title: String, val order: List<String>, val role: Role? = null)

private val boxSpecs = listOf(
    BoxSpec("passing", "Passing", listOf("C/ATT", "YDS", "TD", "INT", "EPA", "RTG", "QBR", "SACKS", "AVG"), Role.DROPBACK),
    BoxSpec("rushing", "Rushing", listOf("CAR", "YDS", "AVG", "TD", "EPA", "LONG"), Role.RUSH),
    BoxSpec("receiving", "Receiving", listOf("REC", "TGTS", "YDS", "TD", "EPA", "AVG", "LONG"), Role.TARGET),
    BoxSpec("defensive", "Defense", listOf("TOT", "SOLO", "SACKS", "TFL", "PD", "QB HTS", "TD")),
    BoxSpec("interceptions", "Interceptions", listOf("INT", "YDS", "TD")),
    BoxSpec("fumbles", "Fumbles", listOf("FUM", "LOST", "REC")),
    BoxSpec("kicking", "Kicking", listOf("FG", "XP", "PTS", "LONG", "PCT")),
    BoxSpec("punting", "Punting", listOf("NO", "AVG", "In 20", "LONG", "TB", "YDS")),
    BoxSpec("kickReturns", "Kick Returns", listOf("NO", "YDS", "AVG", "LONG", "TD")),
    BoxSpec("puntReturns", "Punt Returns", listOf("NO", "YDS", "AVG", "LONG", "TD")),
)

@Composable
private fun BoxTab(state: OpenGame, onRefresh: () -> Unit) {
    val s = state.summary ?: return Waiting(state.summaryError, onRefresh)
    if (s.awayBox.isEmpty() && s.homeBox.isEmpty()) return Message(if (s.state == GameState.PRE) "The box score starts at kickoff." else "No player stats for this game yet.")
    val g = state.game
    CardGrid {
        // Matching tables sit next to each other, which lines the teams up on a wide screen.
        boxSpecs.forEach { spec ->
            listOf(g.away to s.awayBox, g.home to s.homeBox).forEach { (team, box) ->
                val table = box.find { it.key == spec.key }
                if (table != null) item(key = team.id + spec.key) {
                    val players = if (team === g.away) state.advanced?.awayPlayers else state.advanced?.homePlayers
                    BoxTable(team, spec, table, players)
                }
            }
        }
        if (state.advanced != null) item(key = "note", span = StaggeredGridItemSpan.FullLine) {
            Note("EPA is total expected points added on the player's dropbacks, carries or targets, from rbsdm.com. A quarterback's scrambles count as dropbacks.", Modifier.padding(horizontal = 6.dp))
        }
        refreshNote(state.summaryError)
    }
}

@Composable
private fun BoxTable(team: Team, spec: BoxSpec, table: StatTable, players: List<PlayerLine>?) {
    val lines = if (spec.role == null) emptyList() else players.orEmpty().filter { it.role == spec.role }
    // Two teammates can share a short name, and then neither can be matched safely.
    val clash = table.rows.groupingBy { it.shortKey }.eachCount().filterValues { it > 1 }.keys
    val columns = spec.order.filter { if (it == "EPA") lines.isNotEmpty() else it in table.columns }
    fun cells(values: List<String>, epa: PlayerLine?) = columns.map { c ->
        if (c == "EPA") Cell(epa?.epa?.let { signed(it, 1) } ?: "", epaScale(epa?.epa, 10.0)) else Cell(values.getOrNull(table.columns.indexOf(c)) ?: "")
    }
    val rows = table.rows.map { r ->
        DataRow(r.name, cells(r.values, lines.filter { it.name == r.shortKey }.singleOrNull()?.takeIf { r.shortKey !in clash }))
    } + if (table.totals.isNotEmpty() && table.rows.size > 1) listOf(DataRow("Team", cells(table.totals, null), bold = true)) else emptyList()
    Card(null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            Logo(team, 24.dp); Spacer(Modifier.width(8.dp))
            Text("${team.abbr} ${spec.title}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        val widths = columns.mapIndexed { i, c ->
            val longest = maxOf(c.length, rows.maxOf { it.cells[i].text.length })
            Column2(c, (longest * 8 + if (c == "EPA") 20 else 14).dp)
        }
        StatGrid("Player", widths, rows, nameWidth = 128.dp)
    }
}

// ---- Advanced ----

@Composable
private fun AdvancedTab(state: OpenGame, onRefresh: () -> Unit) {
    val g = state.game
    val a = state.advanced ?: return when {
        state.state == GameState.PRE -> Message("Advanced stats start once the game is under way.")
        state.advancedError != null -> Message("Couldn't load advanced stats: ${state.advancedError}", onRefresh)
        !state.advancedLoaded -> Waiting(null, onRefresh)
        g.week.type == 1 -> Message("Advanced stats aren't published for preseason games.")
        else -> Message("rbsdm.com hasn't posted advanced stats for this game yet.", onRefresh)
    }
    val colors = palette.teamColors(g.away, g.home)
    CardGrid {
        if (a.qbs.isNotEmpty()) item(key = "qb") {
            Card("Quarterbacks") {
                val cols = listOf(Column2("Plays", 40.dp), Column2("EPA/play", 60.dp), Column2("EPA", 54.dp), Column2("CPOE", 54.dp), Column2("aDOT", 44.dp), Column2("CMP%", 50.dp))
                StatGrid("QB", cols, a.qbs.map { q ->
                    DataRow(q.name, listOf(
                        Cell("${q.plays}"), ranked(q.epaPerPlay, 2), ranked(q.totalEpa, 1), ranked(q.cpoe, 1),
                        Cell(q.adot.value?.let { dec(it, 1) } ?: "–"), Cell(q.cmpPct?.let { dec(it, 1) } ?: "–"),
                    ), logo = listOf(g.away, g.home).find { it.matches(q.team) }, bold = true)
                }, nameWidth = 104.dp, rowHeight = 38.dp)
            }
        }
        if (a.offense.isNotEmpty()) item(key = "off") { CompareCard("Team Offense", a.offense, g, colors) }
        if (a.defense.isNotEmpty()) item(key = "def") { CompareCard("Team Defense", a.defense, g, colors) }
        listOf(g.away to a.awayPlayers, g.home to a.homePlayers).forEach { (team, players) ->
            if (players.isNotEmpty()) item(key = "p" + team.id) { PlayersCard(team, players) }
        }
        listOf(g.away to a.awaySplits, g.home to a.homeSplits).forEach { (team, splits) ->
            if (splits.isNotEmpty()) item(key = "s" + team.id) { SplitsCard(team, splits) }
        }
        if (a.topPlays.isNotEmpty()) item(key = "top") {
            Card("Biggest Plays by EPA") {
                a.topPlays.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = palette.line)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        (if (g.away.matches(p.team)) g.away else g.home).let { Logo(it, 24.dp) }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(p.text, fontSize = 13.sp, lineHeight = 17.sp)
                            Note(listOf(periodName(p.quarter), p.down).filter { it.isNotEmpty() }.joinToString("  ·  "))
                        }
                        EpaPill(p.epa, 4.0)
                    }
                }
            }
        }
        item(key = "about", span = StaggeredGridItemSpan.FullLine) {
            Note(
                "Green is above and purple below the NFL average, stronger further out. EPA is expected points added; SR is the share of plays with positive EPA; " +
                    "CPOE is completion percentage over expected; havoc counts sacks, tackles for loss, forced fumbles, interceptions and breakups. " +
                    "EPA and points-per-drive bars compare percentiles, so longer is better.\n\nAdvanced stats: rbsdm.com by Ben Baldwin and Sebastian Carl, built on nflfastR. Scores and box scores: ESPN.",
                Modifier.padding(horizontal = 6.dp),
            )
        }
        refreshNote(state.advancedError)
    }
}

private fun ranked(r: Ranked, places: Int) = Cell(r.value?.let { signed(it, places) } ?: "–", r.pct)

@Composable
private fun EpaPill(epa: Double, span: Double) {
    Text(signed(epa, 1), Modifier.background(palette.tint(epaScale(epa, span)), RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
        style = Numbers, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun CompareCard(title: String, rows: List<CompareRow>, g: Game, colors: TeamColors) {
    Card(title) {
        TeamsHeader(g.away, g.home)
        rows.forEach { CompareLine(it.label, it.away, it.home, it.better, it.awayShare, colors) }
    }
}

@Composable
private fun TeamBand(team: Team, title: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(palette.band, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(team, 24.dp); Spacer(Modifier.width(8.dp)); Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
private fun PlayersCard(team: Team, players: List<PlayerLine>) {
    Card("Player Breakdown") {
        TeamBand(team, team.fullName)
        val cols = listOf(Column2("Plays", 44.dp), Column2("EPA/play", 64.dp), Column2("EPA", 58.dp), Column2("SR", 50.dp), Column2("1st%", 50.dp))
        val rows = Role.entries.flatMap { role ->
            val list = players.filter { it.role == role }
            if (list.isEmpty()) emptyList() else listOf(SectionRow(role.label)) + list.map { p ->
                DataRow(p.name, listOf(
                    Cell("${p.plays}"),
                    Cell(p.epaPerPlay?.let { signed(it) } ?: "–", epaScale(p.epaPerPlay, 0.7)),
                    Cell(p.epa?.let { signed(it, 1) } ?: "–", epaScale(p.epa, 10.0)),
                    Cell(p.successPct?.let { "${it.toInt()}%" } ?: "–"),
                    Cell(p.firstDownPct?.let { "${it.toInt()}%" } ?: "–"),
                ))
            }
        }
        StatGrid("Player", cols, rows, nameWidth = 92.dp)
    }
}

@Composable
private fun SplitsCard(team: Team, splits: List<SplitRow>) {
    Card("Offense by Situation") {
        TeamBand(team, team.fullName)
        val cols = listOf(Column2("Plays", 46.dp), Column2("EPA/play", 66.dp), Column2("SR", 54.dp), Column2("1st%", 54.dp))
        StatGrid("", cols, splits.map { r ->
            fun p(v: Ranked) = Cell(v.value?.let { "${Math.round(it)}%" } ?: "–", v.pct)
            DataRow(r.label.replace(" (1st & 2nd)", "").replace(" (3rd & 4th)", ""), listOf(Cell("${r.plays}"), ranked(r.epa, 2), p(r.success), p(r.firstDown)), indent = r.indented, bold = !r.indented)
        }, nameWidth = 96.dp)
    }
}

// ---- Drives ----

@Composable
private fun DrivesTab(state: OpenGame, onRefresh: () -> Unit) {
    val g = state.game
    val drives = state.advanced?.drives?.takeIf { it.isNotEmpty() } ?: state.summary?.drives
    if (drives == null) return Waiting(state.summaryError, onRefresh)
    if (drives.isEmpty()) return Message(if (state.state == GameState.PRE) "Drives appear once the game is under way." else "No drive data for this game.")
    var openDrive by rememberSaveable(g.id) { mutableStateOf<Int?>(null) }
    // Newest first while the game is on, in game order afterwards.
    val order = if (state.state == GameState.LIVE) drives.indices.reversed() else drives.indices
    CardGrid {
        items(order.toList(), key = { it }) { i -> DriveCard(drives[i], g, openDrive == i) { openDrive = if (openDrive == i) null else i } }
        refreshNote(state.summaryError)
    }
}

@Composable
private fun DriveCard(d: Drive, g: Game, open: Boolean, onClick: () -> Unit) {
    val team = if (g.away.matches(d.team)) g.away else g.home
    val epa = d.plays.mapNotNull { it.epa }.takeIf { it.isNotEmpty() }?.sum()
    Card(null, Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = if (open) "Hide plays" else "Show plays", onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(team, 28.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(d.result, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = if (d.scored) palette.good else palette.ink)
                Note("${d.summary}\n${d.start}")
            }
            Column(horizontalAlignment = Alignment.End) {
                if (d.awayScore != null && d.homeScore != null) Text("${d.awayScore}–${d.homeScore}", style = Numbers, fontWeight = FontWeight.Bold)
                if (epa != null) { Spacer(Modifier.height(4.dp)); Row(verticalAlignment = Alignment.CenterVertically) { Note("EPA "); EpaPill(epa, 7.0) } }
            }
        }
        if (open) d.plays.forEach { p ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = palette.line)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Note(listOf(p.down, p.clock).filter { it.isNotBlank() }.joinToString("  ·  "))
                    Text(p.text, fontSize = 13.sp, lineHeight = 17.sp)
                }
                if (p.epa != null) EpaPill(p.epa, 4.0)
            }
        }
    }
}

// ---- Shared ----

@Composable
private fun Waiting(error: String?, onRetry: () -> Unit) {
    if (error != null) Message("Couldn't load this game: $error", onRetry)
    else Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
}

private fun LazyStaggeredGridScope.refreshNote(error: String?) {
    if (error != null) item(key = "stale", span = StaggeredGridItemSpan.FullLine) { Note("Couldn't refresh: $error. Showing the last stats loaded.") }
}
