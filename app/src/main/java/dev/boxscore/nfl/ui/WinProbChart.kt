package dev.boxscore.nfl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.boxscore.nfl.data.Game
import dev.boxscore.nfl.data.WinPoint
import dev.boxscore.nfl.data.periodName
import kotlin.math.roundToInt

/** Away team's side is the top half and home's the bottom. Touch or drag to read a single play. */
@Composable
fun WinProbChart(points: List<WinPoint>, g: Game, colors: TeamColors) {
    var picked by remember(g.id) { mutableStateOf<Int?>(null) }
    val index = picked?.coerceIn(points.indices)
    val p = palette
    val measurer = rememberTextMeasurer()
    val size by rememberUpdatedState(points.size)
    val shown = points[index ?: points.lastIndex]
    val home = shown.home * 100
    val leader = if (home >= 50) g.home else g.away

    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(leader, 24.dp)
        Text("  ${leader.abbr} ${maxOf(home, 100 - home).roundToInt()}%", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Spacer(Modifier.weight(1f))
        Note(if (index == null) "Drag for each play" else shown.period?.let(::periodName).orEmpty())
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.width(36.dp).height(150.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Note(g.away.abbr); Note("50%"); Note(g.home.abbr)
        }
        Canvas(
            Modifier.weight(1f).height(168.dp)
                .semantics { contentDescription = "Win probability chart. ${leader.fullName} ${maxOf(home, 100 - home).roundToInt()} percent." }
                .pointerInput(Unit) {
                    fun at(x: Float) { picked = (x / this.size.width * (size - 1)).roundToInt().coerceIn(0, size - 1) }
                    detectHorizontalDragGestures(onDragStart = { at(it.x) }, onDragEnd = { picked = null }, onDragCancel = { picked = null }) { change, _ -> change.consume(); at(change.position.x) }
                }
                .pointerInput(Unit) {
                    detectTapGestures { picked = (it.x / this.size.width * (size - 1)).roundToInt().coerceIn(0, size - 1) }
                },
        ) {
            val h = 150.dp.toPx()
            val w = this.size.width
            val step = w / (points.size - 1)
            fun y(i: Int) = h * points[i].home
            val line = Path().apply { points.indices.forEach { i -> if (i == 0) moveTo(0f, y(0)) else lineTo(i * step, y(i)) } }
            val area = Path().apply { addPath(line); lineTo(w, h / 2); lineTo(0f, h / 2); close() }

            points.indices.drop(1).forEach { i ->
                val q = points[i].period
                if (q != null && q != points[i - 1].period) {
                    drawLine(p.line, Offset(i * step, 0f), Offset(i * step, h), 1.dp.toPx())
                    drawText(measurer, periodName(q), Offset((i * step + 3.dp.toPx()).coerceAtMost(w - 20.dp.toPx()), h + 2.dp.toPx()), Numbers.copy(color = p.muted, fontSize = 11.sp))
                }
            }
            if (points.first().period != null) drawText(measurer, "Q1", Offset(0f, h + 2.dp.toPx()), Numbers.copy(color = p.muted, fontSize = 11.sp))
            drawLine(p.muted, Offset(0f, h / 2), Offset(w, h / 2), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            clipRect(0f, -4f, w, h / 2) { drawPath(area, colors.away.copy(alpha = 0.22f)); drawPath(line, colors.away, style = stroke) }
            clipRect(0f, h / 2, w, h + 4f) { drawPath(area, colors.home.copy(alpha = 0.22f)); drawPath(line, colors.home, style = stroke) }
            val dot = index ?: points.lastIndex
            if (index != null) drawLine(p.ink, Offset(dot * step, 0f), Offset(dot * step, h), 1.dp.toPx())
            drawCircle(p.card, 6.dp.toPx(), Offset(dot * step, y(dot)))
            drawCircle(if (home >= 50) colors.home else colors.away, 4.dp.toPx(), Offset(dot * step, y(dot)))
        }
    }
    // Keeps its height so the card doesn't jump while dragging.
    if (points.any { it.text != null }) Text(shown.text.orEmpty(), Modifier.fillMaxWidth(), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis)
}
