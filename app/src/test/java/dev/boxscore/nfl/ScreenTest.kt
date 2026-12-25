package dev.boxscore.nfl

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.test.FakeImageLoaderEngine
import coil3.test.default
import com.github.takahirom.roborazzi.captureRoboImage
import dev.boxscore.nfl.data.*
import dev.boxscore.nfl.ui.*
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders each screen from saved data. `./gradlew recordRoborazziDebug` writes PNGs to
 * app/build/screens. Logos are grey squares unless LOGO_DIR points at files named 500-hou.png.
 */
@OptIn(DelicateCoilApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w411dp-h1500dp-xhdpi")
class ScreenTest {
    @get:Rule val rule = createComposeRule()

    private val board = Espn.parseScoreboard(fixture("espn_scoreboard.json"))
    private fun game(id: String) = board.games.single { it.id == id }
    private val final = OpenGame(
        game("401873140"), Espn.parseSummary(fixture("espn_summary_final.json")),
        advanced = Rbsdm.parse(fixture("rbsdm_2026_16_HOU_PHI.json")), advancedLoaded = true, refreshing = false,
    )
    private val live = OpenGame(
        game("401873141"), Espn.parseSummary(fixture("espn_summary_live.json")),
        advanced = Rbsdm.parse(fixture("rbsdm_2026_16_GB_CHI.json")), advancedLoaded = true, refreshing = false,
    )
    private val upcoming = OpenGame(game("401873142"), Espn.parseSummary(fixture("espn_summary_pre.json")), advancedLoaded = true, refreshing = false)

    @Before fun fakeLogos() {
        val dir = System.getenv("LOGO_DIR")?.let(::File)
        val engine = FakeImageLoaderEngine.Builder().intercept({ true }) { chain ->
            val url = chain.request.data.toString()
            val file = dir?.resolve(url.substringAfter("/nfl/").replace('/', '-'))?.takeIf { it.exists() }
            val image = file?.let { BitmapFactory.decodeFile(it.path)?.asImage() } ?: ColorImage(0xFF999999.toInt(), 64, 64)
            coil3.request.SuccessResult(image, chain.request)
        }.build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(RuntimeEnvironment.getApplication()).components { add(engine) }.build())
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent { BoxScoreTheme(dark, content) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private val home = HomeState(board = board, latestSeason = 2026, loading = false)

    @Test fun home() {
        var opened: Game? = null
        shot("home") { HomeScreen(home, {}, {}, {}, { opened = it }) }
        rule.onNodeWithText("Eagles").performClick()
        assert(opened?.id == "401873140")
    }
    @Test fun homeOffline() {
        shot("home_offline") { HomeScreen(HomeState(loading = false, error = "No connection"), {}, {}, {}, {}) }
        rule.onNodeWithText("Try again").assertExists()
    }
    @Test fun gameTab() = shot("game") { GameScreen(final, {}, {}, 0) }
    @Test fun boxTab() {
        shot("box") { GameScreen(final, {}, {}, 1) }
        assert(rule.onAllNodesWithText("C.J. Stroud").fetchSemanticsNodes().size == 2) { "passing and rushing" }
    }
    @Test fun advancedTab() = shot("advanced") { GameScreen(final, {}, {}, 2) }
    @Test @Config(qualifiers = "w411dp-h2600dp-xhdpi") fun advancedTabFull() = shot("advanced_full") { GameScreen(final, {}, {}, 2) }
    @Test @Config(qualifiers = "w360dp-h1000dp-xhdpi") fun advancedNarrow() = shot("advanced_narrow") { GameScreen(final, {}, {}, 2) }
    @Test fun advancedDark() = shot("advanced_dark", dark = true) { GameScreen(final, {}, {}, 2) }
    @Test @Config(qualifiers = "w880dp-h1000dp-xhdpi") fun advancedUnfolded() = shot("advanced_wide") { GameScreen(final, {}, {}, 2) }
    @Test @Config(qualifiers = "w880dp-h1000dp-xhdpi") fun boxUnfolded() = shot("box_wide", dark = true) { GameScreen(final, {}, {}, 1) }
    @Test fun drivesTab() {
        shot("drives_closed") { GameScreen(final, {}, {}, 3) }
        val play = "for 6 yards (11-J.Campbell)"
        rule.onNodeWithText(play, substring = true).assertDoesNotExist()
        rule.onAllNodesWithText("Touchdown")[0].performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/drives.png")
        rule.onNodeWithText(play, substring = true).assertIsDisplayed()
    }
    @Test fun tabsSwitch() {
        shot("tabs") { GameScreen(final, {}, {}, 0) }
        rule.onNodeWithText("Advanced").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Quarterbacks").assertIsDisplayed()
    }
    @Test fun liveGame() = shot("live") { GameScreen(live, {}, {}, 0) }
    @Test fun upcomingGame() = shot("upcoming") { GameScreen(upcoming, {}, {}, 0) }
    @Test fun advancedMissing() {
        shot("advanced_missing") { GameScreen(final.copy(advanced = null), {}, {}, 2) }
        rule.onNodeWithText("hasn't posted", substring = true).assertExists()
    }
    /** Without rbsdm.com the rest of the app still works, with ESPN's drives and no EPA column. */
    @Test fun boxWithoutAdvanced() {
        shot("box_no_advanced") { GameScreen(final.copy(advanced = null), {}, {}, 1) }
        rule.onNodeWithText("EPA").assertDoesNotExist()
    }
}
