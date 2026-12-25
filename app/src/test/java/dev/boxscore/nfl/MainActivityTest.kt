package dev.boxscore.nfl

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.boxscore.nfl.data.*
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class FakeApp : App() {
    var rbsdmDown = false
    override val repository = object : Repository {
        override suspend fun scoreboard(season: Int?, week: Week?) = Espn.parseScoreboard(fixture("espn_scoreboard.json"))
        override suspend fun summary(gameId: String) = Espn.parseSummary(fixture("espn_summary_final.json"))
        override suspend fun advanced(game: Game) = if (rbsdmDown) throw IOException("Server returned 500") else Rbsdm.parse(fixture("rbsdm_2026_16_HOU_PHI.json"))
    }
}

/** Drives the real activity from the week's scores into a game and back. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = FakeApp::class, qualifiers = "w411dp-h1500dp-xhdpi")
class MainActivityTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun openGame() {
        rule.waitUntilAtLeastOneExists(hasText("Eagles"), 5000)
        rule.onNodeWithText("Eagles").performClick()
        rule.waitUntilAtLeastOneExists(hasText("Win Probability"), 5000)
    }

    @Test fun browseAGameAndReturn() {
        openGame()
        rule.onNodeWithText("Advanced").performClick()
        rule.waitUntilAtLeastOneExists(hasText("Team Offense"), 5000)
        rule.onNodeWithText("Team Offense").assertIsDisplayed()
        rule.onNodeWithText("Drives").performClick()
        rule.waitUntilAtLeastOneExists(hasText("7 plays, 30 yards, 4:22", substring = true), 5000)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntilAtLeastOneExists(hasText("Week 16"), 5000)
    }

    @Test fun basicStatsSurviveAnAdvancedOutage() {
        (rule.activity.application as FakeApp).rbsdmDown = true
        openGame()
        rule.onNodeWithText("Box Score").performClick()
        rule.waitUntilAtLeastOneExists(hasText("HOU Passing"), 5000)
        rule.onNodeWithText("Advanced").performClick()
        rule.waitUntilAtLeastOneExists(hasText("Couldn't load advanced stats", substring = true), 5000)
    }
}
