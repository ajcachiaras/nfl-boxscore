package dev.boxscore.nfl.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import dev.boxscore.nfl.data.Team
import kotlin.math.abs
import kotlin.math.sqrt

@Immutable
data class Palette(
    val dark: Boolean, val page: Color, val card: Color, val band: Color, val ink: Color, val muted: Color,
    val line: Color, val good: Color, val bad: Color, val live: Color,
)

val LightPalette = Palette(false, Color.White, Color(0xFFF1F1F6), Color(0xFFD2D2DB), Color(0xFF0B0B0F), Color(0xFF6B6B76), Color(0xFFE0E0E8), Color(0xFF2E8B45), Color(0xFF6F46B8), Color(0xFFC62828))
val DarkPalette = Palette(true, Color(0xFF0D0D11), Color(0xFF1B1B21), Color(0xFF33333D), Color(0xFFF3F3F6), Color(0xFFA0A0AC), Color(0xFF2C2C35), Color(0xFF4DBB69), Color(0xFFA17DE8), Color(0xFFFF6B61))

val LocalPalette = staticCompositionLocalOf { LightPalette }
val palette: Palette @Composable get() = LocalPalette.current

val Numbers = TextStyle(fontSize = 14.sp, fontFeatureSettings = "tnum")

@Composable
fun BoxScoreTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(primary = p.ink, background = p.page, surface = p.page, onSurface = p.ink, surfaceContainer = p.card)
    else lightColorScheme(primary = p.ink, background = p.page, surface = p.page, onSurface = p.ink, surfaceContainer = p.card)
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.ink, content = content)
    }
}

/** Tint behind a number: green above the 50th percentile, purple below, stronger further out. */
fun Palette.tint(pct: Double?): Color {
    if (pct == null) return Color.Transparent
    val d = ((pct - 50) / 50).coerceIn(-1.0, 1.0).toFloat()
    val hue = if (d >= 0) good else bad
    return hue.copy(alpha = 0.07f + 0.38f * abs(d)).compositeOver(card)
}

/** Places a raw EPA figure on the same 0-100 scale. [span] is the value that earns full strength. */
fun epaScale(epa: Double?, span: Double): Double? = epa?.let { 50 + 50 * (it / span).coerceIn(-1.0, 1.0) }

data class TeamColors(val away: Color, val home: Color)

private fun contrast(a: Color, b: Color): Float {
    val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (hi + 0.05f) / (lo + 0.05f)
}

private fun distance(a: Color, b: Color): Float {
    val r = a.red - b.red; val g = a.green - b.green; val bl = a.blue - b.blue
    return sqrt(r * r + g * g + bl * bl)
}

/**
 * Bar colours for a pair of teams. Many teams use near-black, so each colour is nudged until it
 * stands out from the card, and the away side moves to its second colour if the two look alike.
 */
fun Palette.teamColors(away: Team, home: Team): TeamColors {
    fun fit(c: Color): Color {
        var out = c
        val target = if (dark) Color.White else Color.Black
        repeat(12) { if (contrast(out, card) < 2.4f) out = lerp(out, target, 0.12f) }
        return out
    }
    val h = fit(Color(home.color))
    val a = fit(Color(away.color))
    if (distance(a, h) >= 0.28f) return TeamColors(a, h)
    val alt = fit(Color(away.altColor))
    if (distance(alt, h) >= 0.28f) return TeamColors(alt, h)
    val homeAlt = fit(Color(home.altColor))
    if (distance(a, homeAlt) >= 0.28f) return TeamColors(a, homeAlt)
    return TeamColors(lerp(a, muted, 0.6f), h)
}

/** A team colour dark enough to carry white text in the score pill. */
fun pillShade(color: Long): Color {
    var c = Color(color)
    repeat(12) { if (contrast(c, Color.White) < 7f) c = lerp(c, Color.Black, 0.12f) }
    return c
}
