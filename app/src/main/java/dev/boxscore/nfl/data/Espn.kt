package dev.boxscore.nfl.data

import java.time.OffsetDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Reads ESPN's public scoreboard and game summary feeds. */
object Espn {
    private const val BASE = "https://site.api.espn.com/apis/site/v2/sports/football/nfl"

    fun scoreboardUrl(season: Int?, week: Week?) =
        if (season == null || week == null) "$BASE/scoreboard"
        else "$BASE/scoreboard?dates=$season&seasontype=${week.type}&week=${week.number}"

    fun summaryUrl(gameId: String) = "$BASE/summary?event=$gameId"

    fun parseScoreboard(text: String): Scoreboard {
        val root = Json.parseToJsonElement(text)
        val league = root["leagues"][0]
        val weeks = league["calendar"].list.flatMap { period ->
            val type = period["value"].int ?: return@flatMap emptyList()
            if (type !in 1..3) return@flatMap emptyList()
            period["entries"].list.mapNotNull { e ->
                val n = e["value"].int ?: return@mapNotNull null
                val label = e["label"].str ?: "Week $n"
                Week(type, n, if (type == 1) label.replace("Preseason Week", "Pre").replace("Hall of Fame Weekend", "HOF") else label)
            }
        }
        val season = root["season"]["year"].int ?: league["season"]["year"].int ?: 0
        val type = root["season"]["type"].int ?: 2
        val number = root["week"]["number"].int ?: 1
        val week = weeks.find { it.type == type && it.number == number } ?: Week(type, number, "Week $number")
        val games = root["events"].list.mapNotNull { parseGame(it, season, week) }.sortedBy { it.kickoff }
        return Scoreboard(season, week, weeks, games)
    }

    private fun parseGame(e: JsonElement, season: Int, week: Week): Game? {
        val c = e["competitions"][0]
        val away = c["competitors"].list.find { it["homeAway"].str == "away" } ?: return null
        val home = c["competitors"].list.find { it["homeAway"].str == "home" } ?: return null
        val status = c["status"] ?: e["status"]
        val state = parseState(status)
        val sit = c["situation"]
        return Game(
            id = e["id"].str ?: return null,
            season = season,
            week = week,
            kickoff = runCatching { OffsetDateTime.parse(e["date"].str).toInstant() }.getOrNull() ?: return null,
            state = state,
            statusText = status["type"]["shortDetail"].str.orEmpty(),
            away = parseTeam(away), home = parseTeam(home),
            awayScore = if (state == GameState.PRE) null else away["score"].int,
            homeScore = if (state == GameState.PRE) null else home["score"].int,
            possessionTeamId = sit["possession"].str.takeIf { state == GameState.LIVE },
            situation = sit["downDistanceText"].str.takeIf { state == GameState.LIVE },
            redZone = sit["isRedZone"].bool,
            broadcast = c["broadcast"].str?.takeIf { it.isNotBlank() },
            odds = oddsText(c["odds"][0]),
            timeTbd = status["isTBDFlex"].bool || c["timeValid"].str == "false",
        )
    }

    private fun parseState(status: JsonElement?) = when (status["type"]["state"].str) {
        "in" -> GameState.LIVE
        "post" -> GameState.FINAL
        else -> GameState.PRE
    }

    private fun parseTeam(c: JsonElement): Team {
        val t = c["team"]
        val abbr = t["abbreviation"].str ?: "?"
        return Team(
            id = t["id"].str.orEmpty(),
            abbr = abbr,
            name = t["name"].str ?: abbr,
            fullName = t["displayName"].str ?: abbr,
            color = parseColor(t["color"].str, 0xFF3A4452),
            altColor = parseColor(t["alternateColor"].str, 0xFF8A94A6),
            logo = "https://a.espncdn.com/i/teamlogos/nfl/500/${abbr.lowercase()}.png",
            record = (c["records"].list.find { it["type"].str == "total" } ?: c["records"][0])["summary"].str.orEmpty(),
        )
    }

    private fun parseColor(hex: String?, fallback: Long) = hex?.toLongOrNull(16)?.let { 0xFF000000 or it } ?: fallback

    private fun oddsText(o: JsonElement?): String? {
        val line = o["details"].str
        val total = o["overUnder"].num?.let { "O/U ${trim(it)}" }
        return listOfNotNull(line, total).takeIf { it.isNotEmpty() }?.joinToString("  ·  ")
    }

    private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

    fun parseSummary(text: String): GameSummary {
        val root = Json.parseToJsonElement(text)
        val comp = root["header"]["competitions"][0]
        val away = comp["competitors"].list.find { it["homeAway"].str == "away" }
        val home = comp["competitors"].list.find { it["homeAway"].str == "home" }
        val awayId = away["team"]["id"].str ?: away["id"].str
        val state = parseState(comp["status"])
        fun <T> side(items: List<T>, isAway: Boolean, id: (T) -> String?) = items.find { (id(it) == awayId) == isAway }

        val teams = root["boxscore"]["teams"].list
        val aStats = side(teams, true) { it["team"]["id"].str }["statistics"].list
        val hStats = side(teams, false) { it["team"]["id"].str }["statistics"].list
        val players = root["boxscore"]["players"].list
        val leaders = root["leaders"].list
        val aLead = side(leaders, true) { it["team"]["id"].str }["leaders"].list
        val hLead = side(leaders, false) { it["team"]["id"].str }["leaders"].list
        val drives = root["drives"]
        val lastPlay = drives["current"]["plays"].list.lastOrNull().takeIf { state == GameState.LIVE }

        return GameSummary(
            state = state,
            statusText = comp["status"]["type"]["shortDetail"].str.orEmpty(),
            awayScore = away["score"].int.takeIf { state != GameState.PRE },
            homeScore = home["score"].int.takeIf { state != GameState.PRE },
            awayLine = away["linescores"].list.map { it["displayValue"].str ?: "–" },
            homeLine = home["linescores"].list.map { it["displayValue"].str ?: "–" },
            teamStats = if (state == GameState.PRE) seasonStats(aStats, hStats) else gameStats(aStats, hStats),
            teamStatsAreSeason = state == GameState.PRE,
            leaders = aLead.map { it["name"].str to it["displayName"].str }.mapNotNull { (key, label) ->
                fun leader(l: List<JsonElement>) = l.find { it["name"].str == key }["leaders"][0]?.let {
                    Leader(it["athlete"]["shortName"].str ?: it["athlete"]["displayName"].str ?: "", it["displayValue"].str.orEmpty())
                }
                label?.let { LeaderRow(it, leader(aLead), leader(hLead)) }
            },
            scoring = root["scoringPlays"].list.map {
                ScoringPlay(
                    teamId = it["team"]["id"].str.orEmpty(),
                    type = it["scoringType"]["abbreviation"].str ?: it["type"]["abbreviation"].str ?: "",
                    text = it["text"].str.orEmpty(),
                    period = it["period"]["number"].int ?: 0,
                    clock = it["clock"]["displayValue"].str.orEmpty(),
                    away = it["awayScore"].int ?: 0, home = it["homeScore"].int ?: 0,
                )
            },
            awayBox = side(players, true) { it["team"]["id"].str }.let(::parseBox),
            homeBox = side(players, false) { it["team"]["id"].str }.let(::parseBox),
            drives = (drives["previous"].list + listOfNotNull(drives["current"])).distinctBy { it["id"].str }.map(::parseDrive),
            winProb = root["winprobability"].list.mapNotNull { p -> p["homeWinPercentage"].num?.let { WinPoint(it.toFloat(), null, null) } },
            venue = root["gameInfo"]["venue"].let { v ->
                listOfNotNull(v["fullName"].str, v["address"]["city"].str, v["address"]["state"].str).joinToString(", ").ifEmpty { null }
            },
            attendance = root["gameInfo"]["attendance"].int?.takeIf { it > 0 },
            odds = oddsText(root["pickcenter"][0]),
            situation = lastPlay["end"]["downDistanceText"].str,
            lastPlay = lastPlay["text"].str,
        )
    }

    private val gameStatLabels = listOf(
        Triple("totalYards", "Total Yards", false),
        Triple("totalOffensivePlays", "Plays", false),
        Triple("yardsPerPlay", "Yards/Play", false),
        Triple("firstDowns", "1st Downs", false),
        Triple("netPassingYards", "Passing Yards", false),
        Triple("completionAttempts", "Comp/Att", false),
        Triple("yardsPerPass", "Yards/Pass", false),
        Triple("rushingYards", "Rushing Yards", false),
        Triple("rushingAttempts", "Rush Attempts", false),
        Triple("yardsPerRushAttempt", "Yards/Rush", false),
        Triple("thirdDownEff", "3rd Down", false),
        Triple("fourthDownEff", "4th Down", false),
        Triple("redZoneAttempts", "Red Zone TDs", false),
        Triple("sacksYardsLost", "Sacks-Yards Lost", true),
        Triple("turnovers", "Turnovers", true),
        Triple("totalPenaltiesYards", "Penalties-Yards", true),
        Triple("possessionTime", "Possession", false),
    )

    private fun gameStats(a: List<JsonElement>, h: List<JsonElement>) = gameStatLabels.mapNotNull { (key, label, lower) ->
        val av = a.find { it["name"].str == key }["displayValue"].str
        val hv = h.find { it["name"].str == key }["displayValue"].str
        if (av == null || hv == null) null else TeamStat(label, av, hv, lower)
    }

    private fun seasonStats(a: List<JsonElement>, h: List<JsonElement>) = a.mapNotNull { s ->
        val hv = h.find { it["name"].str == s["name"].str }["displayValue"].str ?: return@mapNotNull null
        val label = s["label"].str ?: return@mapNotNull null
        TeamStat(label, s["displayValue"].str ?: return@mapNotNull null, hv, lowerIsBetter = "Allowed" in label)
    }

    private fun parseBox(p: JsonElement?): List<StatTable> = p["statistics"].list.map { s ->
        StatTable(
            key = s["name"].str.orEmpty(),
            columns = s["labels"].list.map { it.str.orEmpty() },
            rows = s["athletes"].list.map { a ->
                val ath = a["athlete"]
                val name = ath["displayName"].str ?: "—"
                StatRow(name, shortKey(ath["firstName"].str, ath["lastName"].str, name), a["stats"].list.map { it.str.orEmpty() })
            }.filter { it.values.isNotEmpty() },
            totals = s["totals"].list.map { it.str.orEmpty() },
        )
    }.filter { it.rows.isNotEmpty() }

    private fun parseDrive(d: JsonElement): Drive {
        val plays = d["plays"].list
        return Drive(
            team = d["team"]["abbreviation"].str.orEmpty(),
            result = d["displayResult"].str ?: "In progress",
            summary = d["description"].str.orEmpty(),
            start = listOfNotNull(
                d["start"]["period"]["number"].int?.let(::periodName),
                d["start"]["clock"]["displayValue"].str,
                d["start"]["text"].str?.let { "from $it" },
            ).joinToString(" "),
            scored = d["isScore"].bool,
            awayScore = plays.lastOrNull()["awayScore"].int,
            homeScore = plays.lastOrNull()["homeScore"].int,
            plays = plays.map {
                Play(it["start"]["shortDownDistanceText"].str.orEmpty(), it["clock"]["displayValue"].str.orEmpty(), it["text"].str.orEmpty(), null)
            }.filter { it.text.isNotEmpty() },
        )
    }
}

fun periodName(p: Int) = when { p <= 4 -> "Q$p"; p == 5 -> "OT"; else -> "${p - 4}OT" }
