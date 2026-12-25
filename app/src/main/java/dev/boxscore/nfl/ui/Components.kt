package dev.boxscore.nfl.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.boxscore.nfl.data.*

object Icons {
    private fun icon(path: String) = ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()
    val Back = icon("M15.4,7.4 L14,6 L8,12 L14,18 L15.4,16.6 L10.8,12 Z")
    val Down = icon("M7.4,8.6 L12,13.2 L16.6,8.6 L18,10 L12,16 L6,10 Z")
    val Refresh = icon("M17.65,6.35 C16.2,4.9 14.21,4 12,4 c-4.42,0 -7.99,3.58 -7.99,8 s3.57,8 7.99,8 c3.73,0 6.84,-2.55 7.73,-6 h-2.08 c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6 s2.69,-6 6,-6 c1.66,0 3.14,0.69 4.22,1.78 L13,11 h7 V4 L17.65,6.35 Z")
}

@Composable
fun Logo(team: Team, size: Dp, onDark: Boolean = palette.dark) {
    AsyncImage(
        model = if (onDark) team.logo.replace("/500/", "/500-dark/") else team.logo,
        contentDescription = null,
        modifier = Modifier.size(size),
    )
}

@Composable
fun Card(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(palette.card, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 14.dp)) {
        if (title != null) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, textAlign = align, color = palette.muted, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
fun Message(text: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = palette.muted, textAlign = TextAlign.Center, fontSize = 15.sp)
        if (onRetry != null) TextButton(onRetry) { Text("Try again") }
    }
}

@Composable
fun TeamsHeader(away: Team, home: Team) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(away, 24.dp); Spacer(Modifier.width(8.dp)); Text(away.abbr, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(home.abbr, fontWeight = FontWeight.SemiBold); Spacer(Modifier.width(8.dp)); Logo(home, 24.dp)
    }
}

/** One stat for both teams, with the better side in bold and an optional split bar. */
@Composable
fun CompareLine(label: String, away: String, home: String, better: Better, awayShare: Float?, colors: TeamColors) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics { contentDescription = "$label: $away to $home" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(away, Modifier.weight(1f), style = Numbers, fontWeight = weight(better == Better.AWAY))
            Text(label, color = palette.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text(home, Modifier.weight(1f), style = Numbers, fontWeight = weight(better == Better.HOME), textAlign = TextAlign.End)
        }
        if (awayShare != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val shape = RoundedCornerShape(2.dp)
                if (awayShare > 0.005f) Box(Modifier.weight(awayShare).fillMaxHeight().background(colors.away, shape))
                if (awayShare < 0.995f) Box(Modifier.weight(1 - awayShare).fillMaxHeight().background(colors.home, shape))
            }
        }
    }
}

private fun weight(bold: Boolean) = if (bold) FontWeight.Bold else FontWeight.Normal

data class Column2(val title: String, val width: Dp)
data class Cell(val text: String, val tint: Double? = null, val bold: Boolean = false)
sealed interface TableRow
data class DataRow(val name: String, val cells: List<Cell>, val logo: Team? = null, val bold: Boolean = false, val indent: Boolean = false) : TableRow
data class SectionRow(val title: String) : TableRow

/** Fades the right edge while there are more columns to scroll to. */
private fun Modifier.fadeEnd(scroll: ScrollState, card: Color) = drawWithContent {
    drawContent()
    if (scroll.canScrollForward) {
        val w = 20.dp.toPx()
        drawRect(Brush.horizontalGradient(listOf(card.copy(alpha = 0f), card), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height))
        val x = size.width - 5.dp.toPx(); val y = 13.dp.toPx(); val d = 4.dp.toPx()
        val ink = Color.Gray
        drawLine(ink, Offset(x - d, y - d), Offset(x, y), 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(ink, Offset(x, y), Offset(x - d, y + d), 1.5.dp.toPx(), StrokeCap.Round)
    }
}

/** Names stay put on the left while the numbers scroll sideways when they don't fit. */
@Composable
fun StatGrid(nameTitle: String, columns: List<Column2>, rows: List<TableRow>, nameWidth: Dp = 118.dp, rowHeight: Dp = 34.dp) {
    val head = TextStyle(color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Spare width goes to the name column so the numbers line up on the right edge.
        val numbers = columns.fold(0.dp) { sum, c -> sum + c.width }
        val names = maxOf(nameWidth, maxWidth - numbers)
        Row {
            Column(Modifier.width(names)) {
                Box(Modifier.height(26.dp), contentAlignment = Alignment.CenterStart) { Text(nameTitle, style = head) }
                rows.forEach { r ->
                    Row(Modifier.height(if (r is SectionRow) 30.dp else rowHeight), verticalAlignment = Alignment.CenterVertically) {
                        when (r) {
                            is SectionRow -> Text(r.title.uppercase(), style = head.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp), modifier = Modifier.semantics { heading() })
                            is DataRow -> {
                                if (r.indent) Spacer(Modifier.width(12.dp))
                                if (r.logo != null) { Logo(r.logo, 20.dp); Spacer(Modifier.width(6.dp)) }
                                Text(r.name, fontSize = 14.sp, fontWeight = if (r.bold) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            val scroll = rememberScrollState()
            Column(Modifier.fadeEnd(scroll, palette.card).horizontalScroll(scroll)) {
                Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically) {
                    columns.forEach { Text(it.title, Modifier.width(it.width).padding(end = 6.dp), style = head, textAlign = TextAlign.End, maxLines = 1) }
                }
                rows.forEach { r ->
                    Row(Modifier.height(if (r is SectionRow) 30.dp else rowHeight), verticalAlignment = Alignment.CenterVertically) {
                        if (r is DataRow) columns.forEachIndexed { i, col ->
                            val cell = r.cells.getOrNull(i) ?: Cell("")
                            Box(Modifier.width(col.width), contentAlignment = Alignment.CenterEnd) {
                                val base = if (cell.tint != null) Modifier.background(palette.tint(cell.tint), RoundedCornerShape(5.dp)) else Modifier
                                Text(cell.text, base.padding(horizontal = 6.dp, vertical = 4.dp), style = Numbers, maxLines = 1,
                                    fontWeight = if (cell.tint != null || r.bold || cell.bold) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}

fun Team.matches(abbr: String) = this.abbr == abbr || nflverseAbbr(this.abbr) == abbr
