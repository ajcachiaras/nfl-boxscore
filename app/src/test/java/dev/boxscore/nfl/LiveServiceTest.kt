package dev.boxscore.nfl

import dev.boxscore.nfl.data.*
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Reads the real services. Off by default; run with LIVE_SERVICES=1 to see whether either feed has changed. */
class LiveServiceTest {
    @Test fun currentWeekLoads() = runBlocking {
        assumeTrue(System.getenv("LIVE_SERVICES") == "1")
        val repo = NetworkRepository(Files.createTempDirectory("box").toFile())
        val board = repo.scoreboard(null, null)
        assertTrue(board.games.isNotEmpty())
        board.games.filter { it.state != GameState.PRE }.take(3).forEach { g ->
            val s = repo.summary(g.id)
            val a = repo.advanced(g)
            println("${g.away.abbr} ${s.awayScore} @ ${g.home.abbr} ${s.homeScore} ${s.statusText}: box ${s.awayBox.size}/${s.homeBox.size}, drives ${s.drives.size}, advanced ${a?.offense?.map { "${it.label} ${it.away}/${it.home}" }}")
            assertTrue(s.awayBox.isNotEmpty())
        }
        val old = repo.scoreboard(2020, Week(3, 5, "Super Bowl"))
        val sb = old.games.single()
        println("${sb.rbsdmId}: ${repo.advanced(sb)?.qbs}")
        assertNotNull(repo.advanced(sb))
        val last = repo.scoreboard(2025, Week(2, 3, "Week 3"))
        assertEquals(2025 to 3, last.season to last.week.number)
        assertTrue(last.games.all { it.state == GameState.FINAL })
    }
}
