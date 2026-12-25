package dev.boxscore.nfl.data

import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Reads the per-game files behind rbsdm.com/box_scores (Ben Baldwin and Sebastian Carl).
 * Tables there are rows of plain arrays, so columns are read by position.
 */
object Rbsdm {
    fun gameUrl(id: String) = "https://rbsdm.com/box_scores/games/$id.json"

    fun parse(text: String): Advanced {
        val g = Json.parseToJsonElement(text)
        val defense = g["defensive"].list
        val turnovers = g["turnovers"].list
        return Advanced(
            qbs = g["qbs"].list.map { q ->
                QbLine(
                    name = q[0].str.orEmpty(), team = q[1].str.orEmpty(), plays = q[2].int ?: 0,
                    epaPerPlay = Ranked(q[3].num, q[4].num), totalEpa = Ranked(q[6].num, q[7].num),
                    adot = Ranked(q[9].num, q[10].num), cmpPct = q[12].num, xCmpPct = q[13].num,
                    cpoe = Ranked(q[14].num, q[15].num),
                )
            }.sortedBy { it.team != g["away"].str },
            offense = offense(g["teamstats"].list, g["series"].list, turnovers),
            defense = defense(g["teamstats"].list, defense, turnovers),
            awaySplits = splits(g["team_away"]), homeSplits = splits(g["team_home"]),
            awayPlayers = players(g["player_away"]), homePlayers = players(g["player_home"]),
            topPlays = g["plays_epa"].list.mapNotNull { p ->
                val down = p[2].int
                BigPlay(
                    team = p[0].str.orEmpty(), quarter = p[1].int ?: 0,
                    down = if (down != null && down > 0) "${ordinal(down)} & ${p[3].int}" else "",
                    text = clean(p[4].str.orEmpty()), epa = p[5].num ?: return@mapNotNull null,
                )
            },
            drives = drives(g),
            winProb = winProb(g["wp"].list),
        )
    }

    // teamstats row: label, format, away value, away percentile, away colour, home value, home percentile, home colour
    private fun offense(stats: List<JsonElement>, series: List<JsonElement>, turnovers: List<JsonElement>): List<CompareRow> {
        fun row(source: String, label: String): CompareRow? {
            val r = stats.find { it[0].str == source } ?: return null
            val a = r[2].num ?: return null
            val h = r[5].num ?: return null
            val fmt: (Double) -> String = when (r[1].str) {
                "pct" -> ::pct
                "num3" -> ::signed
                else -> { d -> dec(d, 1) }
            }
            // EPA can be negative on either side, so its bar compares percentiles instead of raw values.
            return if (r[1].str == "num3") compare(label, fmt(a), fmt(h), a, h, r[3].num, r[6].num) else compare(label, fmt(a), fmt(h), a, h)
        }
        val all = series.find { it[0].str == "All series" }
        val seriesRow = all?.let {
            val a = it[2].num; val h = it[5].num
            if (a == null || h == null) null else compare("Series Conversion Rate", pct(a / 100), pct(h / 100), a, h)
        }
        return listOfNotNull(
            row("EPA/Play", "EPA/Play"),
            row("EPA/Dropback", "EPA/Dropback (Pass)"),
            row("EPA/Rush", "EPA/Rush"),
            row("Success Rate", "Success Rate"),
            row("Explosive Play Rate", "Explosive Play %"),
            seriesRow,
            row("Yards/Play", "Yards/Play"),
            row("Yards/Dropback", "Yards/Dropback"),
            row("3rd Down Success Rate", "3rd Down Success Rate"),
            row("Red Zone TD Rate", "Red Zone TD Rate"),
            count(turnovers, "Turnovers", "Turnovers", lowerIsBetter = true),
            turnoverEpa(turnovers, "Turnover EPA, offense", "Turnover EPA"),
        )
    }

    // defensive row: label, indent, away value, home value, away percentile, colour, home percentile, colour.
    // Values such as "9 (15%)" are text; percentiles already count fewer points allowed as better.
    private fun defense(stats: List<JsonElement>, rows: List<JsonElement>, turnovers: List<JsonElement>): List<CompareRow> {
        fun rate(source: String, label: String): CompareRow? {
            val r = stats.find { it[0].str == source } ?: return null
            val a = r[2].num ?: return null
            val h = r[5].num ?: return null
            return compare(label, pct(a), pct(h), a, h)
        }
        fun row(source: String, label: String, byPercentile: Boolean = false): CompareRow? {
            val r = rows.find { it[0].str == source } ?: return null
            val a = r[2].str ?: return null
            val h = r[3].str ?: return null
            val an = a.substringBefore(' ').toDoubleOrNull() ?: return null
            val hn = h.substringBefore(' ').toDoubleOrNull() ?: return null
            return if (byPercentile) compare(label, a, h, an, hn, r[4].num, r[6].num) else compare(label, a, h, an, hn)
        }
        return listOfNotNull(
            rate("Havoc Rate", "Havoc Rate"),
            row("Havoc Plays Created", "Havoc Plays Created")?.copy(awayShare = null),
            row("Points Allowed/Drive", "Points Allowed/Drive", byPercentile = true),
            row("Sacks Generated", "Sacks"),
            row("QB Hits", "QB Hits"),
            rate("Def Run Stuff Rate", "Run Stuff Rate"),
            row("Three-and-Outs Forced", "Three-and-Outs Forced"),
            row("Pass Breakups", "Pass Breakups"),
            row("Interceptions", "Interceptions"),
            row("Fumbles Forced", "Fumbles Forced"),
            turnoverEpa(turnovers, "Turnover EPA, defense", "Turnover EPA (Defense)"),
        )
    }

    private fun count(rows: List<JsonElement>, source: String, label: String, lowerIsBetter: Boolean): CompareRow? {
        val r = rows.find { it[0].str == source } ?: return null
        val a = r[2].num ?: return null
        val h = r[3].num ?: return null
        val c = compare(label, a.toInt().toString(), h.toInt().toString(), a, h)
        return if (lowerIsBetter) c.copy(better = flip(c.better)) else c
    }

    private fun turnoverEpa(rows: List<JsonElement>, source: String, label: String): CompareRow? {
        val r = rows.find { it[0].str == source } ?: return null
        val a = r[2].num ?: return null
        val h = r[3].num ?: return null
        return CompareRow(label, signed(a), signed(h), null, better(a, h))
    }

    private fun flip(b: Better) = when (b) { Better.AWAY -> Better.HOME; Better.HOME -> Better.AWAY; else -> b }
    private fun better(a: Double, h: Double) = when { a > h -> Better.AWAY; h > a -> Better.HOME; else -> Better.NEITHER }

    private fun compare(label: String, aText: String, hText: String, a: Double, h: Double, aPct: Double? = null, hPct: Double? = null): CompareRow {
        val x = aPct ?: a
        val y = hPct ?: h
        val share = if (x + y > 0) (x / (x + y)).toFloat().coerceIn(0f, 1f) else null
        return CompareRow(label, aText, hText, share, better(x, y))
    }

    private fun splits(rows: JsonElement?) = rows.list.map { r ->
        SplitRow(
            label = r[0].str.orEmpty(), indented = r[1].int == 1, plays = r[11].int ?: 0,
            epa = Ranked(r[2].num, r[3].num),
            success = Ranked(r[5].num?.times(100), r[6].num),
            firstDown = Ranked(r[8].num?.times(100), r[9].num),
        )
    }

    private fun players(rows: JsonElement?) = rows.list.mapNotNull { r ->
        val role = when (r[0].str) {
            "Dropbacks" -> Role.DROPBACK
            "Rush attempts" -> Role.RUSH
            "Pass targets" -> Role.TARGET
            else -> return@mapNotNull null
        }
        PlayerLine(role, r[1].str.orEmpty(), r[6].int ?: 0, r[2].num, r[3].num, r[4].num, r[5].num)
    }

    // drives: number, team, quarter, clock, away score before, home score before, yards to go, play count, result, ...
    // drivechart: number, team, half, start, end, yards, result, plays, time, away score after, home score after, text, scored
    private fun drives(g: JsonElement): List<Drive> {
        val chart = g["drivechart"].list.associateBy { it[0].int }
        val plays = g["driveplays"].list.groupBy { it[0].int }
        return g["drives"].list.map { d ->
            val c = chart[d[0].int]
            Drive(
                team = d[1].str.orEmpty(),
                result = d[8].str ?: "In progress",
                summary = c?.let { "${it[7].int ?: 0} plays, ${it[5].int ?: 0} yards, ${it[8].str.orEmpty()}" } ?: "${d[7].int ?: 0} plays",
                start = "${periodName(d[2].int ?: 0)} ${d[3].str.orEmpty()}" + (d[6].int?.let { " from ${fieldPosition(it)}" } ?: ""),
                scored = c?.let { it[12].int == 1 } ?: false,
                awayScore = c[9].int ?: d[4].int, homeScore = c[10].int ?: d[5].int,
                plays = plays[d[0].int].orEmpty().map { p ->
                    Play(p[4].str.orEmpty(), p[5].str.orEmpty().substringAfter(' '), clean(p[6].str.orEmpty()), p[7].num)
                },
            )
        }
    }

    // wp: game seconds left (starting again from the top in overtime), home win probability, text, down
    private fun winProb(rows: List<JsonElement>): List<WinPoint> {
        var last = Int.MAX_VALUE
        var overtime = false
        return rows.mapNotNull { r ->
            val secs = r[0].int ?: return@mapNotNull null
            val home = r[1].num ?: return@mapNotNull null
            if (secs > last) overtime = true
            last = secs
            val period = if (overtime) 5 else 4 - ((secs - 1).coerceAtLeast(0) / 900).coerceAtMost(3)
            WinPoint(home.toFloat(), period, r[2].str?.takeIf { it.isNotBlank() && it != "GAME" })
        }
    }

    private fun fieldPosition(yardsToGoal: Int) = when {
        yardsToGoal > 50 -> "own ${100 - yardsToGoal}"
        yardsToGoal == 50 -> "midfield"
        else -> "opp $yardsToGoal"
    }

    /** Drops the leading "(12:34)" clock, which is shown separately. */
    private fun clean(desc: String) = desc.replace(Regex("^\\(\\d*:\\d{2}\\)\\s*"), "")
    private fun ordinal(n: Int) = when (n) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th" }
}

fun pct(fraction: Double) = "${(fraction * 100).roundToInt()}%"
fun dec(d: Double, places: Int): String {
    val s = String.format(Locale.ROOT, "%.${places}f", d)
    return if (s.trimStart('-').all { it == '0' || it == '.' }) s.trimStart('-') else s
}
fun signed(d: Double, places: Int = 2): String = dec(d, places).let { if (it.startsWith("-")) it else "+$it" }
