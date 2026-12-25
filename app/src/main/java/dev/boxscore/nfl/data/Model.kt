package dev.boxscore.nfl.data

import java.time.Instant

enum class GameState { PRE, LIVE, FINAL }

/** One week in the schedule. [type] follows ESPN: 1 preseason, 2 regular season, 3 postseason. */
data class Week(val type: Int, val number: Int, val label: String)

data class Team(
    val id: String,
    val abbr: String,
    val name: String,
    val fullName: String,
    val color: Long,
    val altColor: Long,
    val logo: String,
    val record: String,
)

data class Game(
    val id: String,
    val season: Int,
    val week: Week,
    val kickoff: Instant,
    val state: GameState,
    val statusText: String,
    val away: Team,
    val home: Team,
    val awayScore: Int?,
    val homeScore: Int?,
    val possessionTeamId: String? = null,
    val situation: String? = null,
    val redZone: Boolean = false,
    val broadcast: String? = null,
    val odds: String? = null,
    val timeTbd: Boolean = false,
) {
    /** The game's id on rbsdm.com, or null for games that site does not cover. */
    val rbsdmId: String?
        get() {
            val w = when (week.type) {
                2 -> week.number
                // nflverse numbers the postseason on from the last regular season week, which was 17
                // until 2021. ESPN's own number for the Super Bowl moves (5 while the Pro Bowl had
                // a week, 4 without it), so go by name.
                3 -> (if (season >= 2021) 18 else 17) + when {
                    "Super Bowl" in week.label -> 4
                    "Pro Bowl" in week.label || week.number > 3 -> return null
                    else -> week.number
                }
                else -> return null
            }
            if (season < 2020) return null
            return "%d_%02d_%s_%s".format(java.util.Locale.ROOT, season, w, nflverseAbbr(away.abbr), nflverseAbbr(home.abbr))
        }
}

fun nflverseAbbr(espn: String) = when (espn) { "WSH" -> "WAS"; "LAR" -> "LA"; else -> espn }

data class Scoreboard(val season: Int, val week: Week, val weeks: List<Week>, val games: List<Game>)

// ---- Basic stats (ESPN) ----

data class GameSummary(
    val state: GameState,
    val statusText: String,
    val awayScore: Int?,
    val homeScore: Int?,
    val awayLine: List<String>,
    val homeLine: List<String>,
    val teamStats: List<TeamStat>,
    /** True when [teamStats] holds season averages, which is what ESPN sends before kickoff. */
    val teamStatsAreSeason: Boolean,
    val leaders: List<LeaderRow>,
    val scoring: List<ScoringPlay>,
    val awayBox: List<StatTable>,
    val homeBox: List<StatTable>,
    val drives: List<Drive>,
    val winProb: List<WinPoint>,
    val venue: String?,
    val attendance: Int?,
    val odds: String?,
    /** Live games only. */
    val situation: String?,
    val lastPlay: String?,
)

data class TeamStat(val label: String, val away: String, val home: String, val lowerIsBetter: Boolean = false)
data class Leader(val name: String, val line: String)
data class LeaderRow(val label: String, val away: Leader?, val home: Leader?)
data class ScoringPlay(val teamId: String, val type: String, val text: String, val period: Int, val clock: String, val away: Int, val home: Int)
data class StatTable(val key: String, val columns: List<String>, val rows: List<StatRow>, val totals: List<String>)
data class StatRow(val name: String, val shortKey: String, val values: List<String>)

data class Drive(
    val team: String,
    val result: String,
    val summary: String,
    val start: String,
    val scored: Boolean,
    val awayScore: Int?,
    val homeScore: Int?,
    val plays: List<Play>,
)
data class Play(val down: String, val clock: String, val text: String, val epa: Double?)

/** Home win probability (0 to 1) after one play. The period and text are missing from ESPN's version. */
data class WinPoint(val home: Float, val period: Int?, val text: String?)

// ---- Advanced stats (rbsdm.com) ----

data class Advanced(
    val qbs: List<QbLine>,
    val offense: List<CompareRow>,
    val defense: List<CompareRow>,
    val awaySplits: List<SplitRow>,
    val homeSplits: List<SplitRow>,
    val awayPlayers: List<PlayerLine>,
    val homePlayers: List<PlayerLine>,
    val topPlays: List<BigPlay>,
    val drives: List<Drive>,
    val winProb: List<WinPoint>,
)

/** A number with its percentile (0-100, higher is always better) against past NFL games. */
data class Ranked(val value: Double?, val pct: Double?)

data class QbLine(
    val name: String, val team: String, val plays: Int,
    val epaPerPlay: Ranked, val totalEpa: Ranked, val cpoe: Ranked, val adot: Ranked,
    val cmpPct: Double?, val xCmpPct: Double?,
)

enum class Better { AWAY, HOME, NEITHER }

/** [awayShare] is the away side's part of the comparison bar, or null when no bar should be drawn. */
data class CompareRow(val label: String, val away: String, val home: String, val awayShare: Float?, val better: Better)

data class SplitRow(val label: String, val indented: Boolean, val plays: Int, val epa: Ranked, val success: Ranked, val firstDown: Ranked)

enum class Role(val label: String) { DROPBACK("Dropbacks"), RUSH("Rushing"), TARGET("Receiving") }
data class PlayerLine(val role: Role, val name: String, val plays: Int, val epaPerPlay: Double?, val epa: Double?, val successPct: Double?, val firstDownPct: Double?)
data class BigPlay(val team: String, val quarter: Int, val down: String, val text: String, val epa: Double)

/** "C.J. Stroud" -> "C.Stroud", the form rbsdm.com uses, so the two sources can be joined. */
fun shortKey(first: String?, last: String?, display: String): String {
    val f = first?.takeIf { it.isNotBlank() } ?: display.substringBefore(' ')
    val l = (last?.takeIf { it.isNotBlank() } ?: display.substringAfter(' ', display))
        .replace(Regex("\\s+(Jr\\.?|Sr\\.?|II|III|IV|V)$"), "")
    return "${f.first().uppercaseChar()}.$l"
}
