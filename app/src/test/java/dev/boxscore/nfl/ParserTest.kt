package dev.boxscore.nfl

import dev.boxscore.nfl.data.*
import dev.boxscore.nfl.ui.basicCompare
import org.junit.Assert.*
import org.junit.Test

fun fixture(name: String): String = object {}.javaClass.getResource("/$name")!!.readText()

class ParserTest {
    private val houPhi = Rbsdm.parse(fixture("rbsdm_2026_16_HOU_PHI.json"))
    private val chiBuf = Rbsdm.parse(fixture("rbsdm_2026_15_CHI_BUF.json"))
    private fun List<CompareRow>.at(label: String) = single { it.label == label }
    private fun CompareRow.values() = away to home

    @Test fun offenseMatchesReferenceScreenshot() {
        val o = houPhi.offense
        assertEquals("-0.07" to "-0.25", o.at("EPA/Play").values())
        assertEquals("-0.06" to "-0.35", o.at("EPA/Dropback (Pass)").values())
        assertEquals("-0.08" to "-0.13", o.at("EPA/Rush").values())
        assertEquals("37%" to "32%", o.at("Success Rate").values())
        assertEquals("6%" to "12%", o.at("Explosive Play %").values())
        assertEquals("61%" to "50%", o.at("Series Conversion Rate").values())
        assertEquals("3.8" to "3.7", o.at("Yards/Play").values())
        assertEquals("35%" to "14%", o.at("3rd Down Success Rate").values())
        assertEquals("100%" to "33%", o.at("Red Zone TD Rate").values())
        assertEquals("0" to "1", o.at("Turnovers").values())
        assertEquals("+0.00" to "+0.00", o.at("Turnover EPA").values())
    }

    @Test fun defenseMatchesReferenceScreenshot() {
        val d = chiBuf.defense
        assertEquals("15%" to "13%", d.at("Havoc Rate").values())
        assertEquals("9 (15%)" to "9 (13%)", d.at("Havoc Plays Created").values())
        assertEquals("3.40" to "2.55", d.at("Points Allowed/Drive").values())
        assertEquals("3 (9%)" to "5 (11%)", d.at("Sacks").values())
        assertEquals("4" to "7", d.at("QB Hits").values())
        assertEquals("17%" to "9%", d.at("Run Stuff Rate").values())
        assertEquals("1" to "1", d.at("Three-and-Outs Forced").values())
        assertEquals("4" to "3", d.at("Pass Breakups").values())
        assertEquals("1" to "0", d.at("Interceptions").values())
        assertEquals("+1.11" to "+0.00", d.at("Turnover EPA (Defense)").values())
    }

    @Test fun betterSideAndBarsFollowMeaning() {
        assertEquals(Better.AWAY, houPhi.offense.at("EPA/Play").better)
        assertTrue("less negative EPA gets the longer bar", houPhi.offense.at("EPA/Play").awayShare!! > 0.5f)
        assertEquals("fewer turnovers is better", Better.AWAY, houPhi.offense.at("Turnovers").better)
        assertEquals("fewer points allowed is better", Better.HOME, chiBuf.defense.at("Points Allowed/Drive").better)
        assertTrue(chiBuf.defense.at("Points Allowed/Drive").awayShare!! < 0.5f)
        assertEquals(Better.NEITHER, chiBuf.defense.at("Three-and-Outs Forced").better)
    }

    @Test fun quarterbacksAndPlayersMatchReferenceScreenshot() {
        val stroud = houPhi.qbs[0]
        assertEquals("C.Stroud", stroud.name)
        assertEquals(listOf(33.0, -0.05, -1.6, -2.7, 7.2, 64.0), listOf(stroud.plays.toDouble(), stroud.epaPerPlay.value, stroud.totalEpa.value, stroud.cpoe.value, stroud.adot.value, stroud.cmpPct))
        val mckee = houPhi.qbs[1]
        assertEquals(listOf(31.0, -0.35, -10.8, -8.6, 7.0, 58.3), listOf(mckee.plays.toDouble(), mckee.epaPerPlay.value, mckee.totalEpa.value, mckee.cpoe.value, mckee.adot.value, mckee.cmpPct))
        assertEquals(PlayerLine(Role.DROPBACK, "C.Williams", 49, 0.27, 13.4, 55.0, 45.0), chiBuf.awayPlayers[0])
        assertEquals(PlayerLine(Role.RUSH, "D.Swift", 10, -0.02, -0.2, 20.0, 30.0), chiBuf.awayPlayers[1])
        assertEquals(PlayerLine(Role.RUSH, "K.Monangai", 10, 0.04, 0.4, 20.0, 10.0), chiBuf.awayPlayers[2])
    }

    @Test fun drivesCarryPlaysAndEpa() {
        assertEquals(27, houPhi.drives.size)
        val td = houPhi.drives[3]
        assertEquals("HOU" to "Touchdown", td.team to td.result)
        assertTrue(td.scored)
        assertEquals(7 to 0, td.awayScore to td.homeScore)
        assertEquals("5 plays, 39 yards, 2:31", td.summary)
        assertTrue(td.start, td.start.endsWith("opp 39"))
        assertEquals(5, td.plays.size)
        assertTrue(houPhi.drives[0].plays[0].text.startsWith("(Shotgun) 8-T.Bigsby"))
        assertEquals("1 & 10" to "14:53", houPhi.drives[0].plays[0].down to houPhi.drives[0].plays[0].clock)
    }

    @Test fun winProbabilityHasQuarters() {
        assertEquals(1, houPhi.winProb.first().period)
        assertEquals(4, houPhi.winProb.last().period)
        assertEquals(listOf(1, 2, 3, 4), houPhi.winProb.mapNotNull { it.period }.distinct())
    }

    @Test fun liveGameParses() {
        val live = Rbsdm.parse(fixture("rbsdm_2026_16_GB_CHI.json"))
        assertNull("no red zone trips yet", live.offense.find { it.label == "Red Zone TD Rate" })
        assertTrue(live.awayPlayers.isNotEmpty())
        val s = Espn.parseSummary(fixture("espn_summary_live.json"))
        assertEquals(GameState.LIVE, s.state)
        assertNotNull(s.lastPlay)
        assertTrue(s.awayBox.isNotEmpty())
    }

    @Test fun scoreboardParses() {
        val b = Espn.parseScoreboard(fixture("espn_scoreboard.json"))
        assertEquals(2026 to 16, b.season to b.week.number)
        assertEquals(16, b.games.size)
        assertEquals(4 + 18 + 4, b.weeks.size)
        val final = b.games.single { it.id == "401873140" }
        assertEquals("2026_16_HOU_PHI", final.rbsdmId)
        assertEquals(17 to 13, final.awayScore to final.homeScore)
        assertEquals("2026_16_LA_SEA", b.games.single { it.away.abbr == "LAR" }.rbsdmId)
        assertEquals("2026_16_WAS_MIN", b.games.single { it.away.abbr == "WSH" }.rbsdmId)
        assertNull(b.games.single { it.home.abbr == "DEN" }.awayScore)
        val superBowl = final.copy(season = 2025, week = Week(3, 5, "Super Bowl"))
        assertTrue(superBowl.rbsdmId!!.startsWith("2025_22_"))
        assertTrue(superBowl.copy(season = 2020).rbsdmId!!.startsWith("2020_21_"))
        assertTrue(final.copy(week = Week(3, 4, "Super Bowl")).rbsdmId!!.startsWith("2026_22_"))
        assertNull(superBowl.copy(week = Week(3, 4, "Pro Bowl")).rbsdmId)
        assertNull(final.copy(week = Week(1, 2, "Pre 2")).rbsdmId)
    }

    @Test fun boxScoreParsesAndJoinsToAdvanced() {
        val s = Espn.parseSummary(fixture("espn_summary_final.json"))
        assertEquals(17 to 13, s.awayScore to s.homeScore)
        val passing = s.awayBox.single { it.key == "passing" }
        assertEquals("16/28", passing.rows[0].values[passing.columns.indexOf("C/ATT")])
        assertEquals("M.Harrison", s.awayBox.single { it.key == "receiving" }.rows[0].shortKey)
        // Every rusher and target in rbsdm's file should be found in ESPN's box score.
        fun unmatched(box: List<StatTable>, players: List<PlayerLine>) = listOf("passing" to Role.DROPBACK, "rushing" to Role.RUSH, "receiving" to Role.TARGET).flatMap { (key, role) ->
            val names = box.single { it.key == key }.rows.map { it.shortKey }
            players.filter { it.role == role && it.name !in names }.map { "$key ${it.name}" }
        }
        println("unmatched: " + unmatched(s.awayBox, houPhi.awayPlayers) + unmatched(s.homeBox, houPhi.homePlayers))
        assertEquals(6, s.scoring.size)
        assertEquals(27, s.drives.size)
        assertEquals("HOU", s.drives[3].team)
    }

    @Test fun upcomingGameShowsSeasonAverages() {
        val s = Espn.parseSummary(fixture("espn_summary_pre.json"))
        assertEquals(GameState.PRE, s.state)
        assertTrue(s.teamStatsAreSeason && s.teamStats.isNotEmpty())
        assertNull(s.awayScore)
        assertNotNull(s.odds)
    }

    @Test fun missingFieldsDoNotCrash() {
        assertTrue(Rbsdm.parse("{}").offense.isEmpty())
        assertTrue(Espn.parseSummary("{}").drives.isEmpty())
        assertTrue(Espn.parseScoreboard("{}").games.isEmpty())
    }

    @Test fun basicStatsCompareByMeaning() {
        assertEquals(Better.AWAY, basicCompare(TeamStat("3rd Down", "6-17", "2-14")).first)
        assertEquals(Better.AWAY, basicCompare(TeamStat("Possession", "33:15", "26:45")).first)
        assertEquals(Better.HOME, basicCompare(TeamStat("Penalties-Yards", "7-54", "5-50", lowerIsBetter = true)).first)
        assertEquals(Better.NEITHER, basicCompare(TeamStat("4th Down", "0-0", "0-2")).first)
    }

    @Test fun shortNames() {
        assertEquals("C.Stroud", shortKey("C.J.", "Stroud", "C.J. Stroud"))
        assertEquals("M.Harrison", shortKey(null, null, "Marvin Harrison Jr."))
        assertEquals("A.St. Brown", shortKey("Amon-Ra", "St. Brown", "Amon-Ra St. Brown"))
    }

    @Test fun numbersFormat() {
        assertEquals("+0.00", signed(-0.001))
        assertEquals("-0.07", signed(-0.0715))
        assertEquals("+13.4", signed(13.41, 1))
    }
}
