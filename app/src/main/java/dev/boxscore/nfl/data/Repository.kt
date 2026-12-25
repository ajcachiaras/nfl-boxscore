package dev.boxscore.nfl.data

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request

interface Repository {
    suspend fun scoreboard(season: Int?, week: Week?): Scoreboard
    suspend fun summary(gameId: String): GameSummary
    /** Null when rbsdm.com has nothing for the game, for example before kickoff or in preseason. */
    suspend fun advanced(game: Game): Advanced?
}

class NetworkRepository(cacheDir: File) : Repository {
    // The disk cache makes repeat reads conditional (both servers answer 304 when nothing changed)
    // and keeps games that were already opened readable offline.
    private val client = OkHttpClient.Builder()
        .cache(Cache(File(cacheDir, "http"), 40L * 1024 * 1024))
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private class Missing : IOException("Not found")

    private suspend fun <T> load(url: String, parse: (String) -> T): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).cacheControl(CacheControl.Builder().maxAge(0, TimeUnit.SECONDS).build()).build()
        val text = try {
            fetch(request)
        } catch (e: Missing) {
            throw e
        } catch (e: IOException) {
            try {
                fetch(request.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build())
            } catch (_: IOException) {
                throw e
            }
        }
        parse(text)
    }

    private fun fetch(request: Request): String = client.newCall(request).execute().use { r ->
        when {
            r.code == 404 -> throw Missing()
            !r.isSuccessful -> throw IOException("Server returned ${r.code}")
            else -> r.body!!.string()
        }
    }

    override suspend fun scoreboard(season: Int?, week: Week?) = load(Espn.scoreboardUrl(season, week), Espn::parseScoreboard)

    override suspend fun summary(gameId: String) = load(Espn.summaryUrl(gameId), Espn::parseSummary)

    override suspend fun advanced(game: Game): Advanced? {
        if (game.state == GameState.PRE) return null
        val id = game.rbsdmId ?: return null
        return try {
            load(Rbsdm.gameUrl(id), Rbsdm::parse).takeIf { it.offense.isNotEmpty() || it.awayPlayers.isNotEmpty() }
        } catch (_: Missing) {
            null
        }
    }
}
