package dev.boxscore.nfl

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.boxscore.nfl.data.NetworkRepository
import dev.boxscore.nfl.data.Repository
import dev.boxscore.nfl.ui.BoxScoreTheme
import dev.boxscore.nfl.ui.GameScreen
import dev.boxscore.nfl.ui.HomeScreen

open class App : Application() {
    open val repository: Repository by lazy { NetworkRepository(cacheDir) }
}

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels { MainViewModel.factory((application as App).repository) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BoxScoreTheme {
                val home by model.home.collectAsStateWithLifecycle()
                val open by model.open.collectAsStateWithLifecycle()
                val current = open
                BackHandler(enabled = current != null) { model.closeGame() }
                if (current == null) {
                    PollWhileVisible(home.selection) { model.refreshHome() }
                    HomeScreen(home, onSeason = model::selectSeason, onWeek = model::selectWeek, onRefresh = model::reloadHome, onGame = model::openGame)
                } else {
                    PollWhileVisible(current.game.id) { model.refreshGame() }
                    GameScreen(current, onBack = model::closeGame, onRefresh = model::reloadGame)
                }
            }
        }
    }
}
