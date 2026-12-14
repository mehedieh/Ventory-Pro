package com.mehedieh.ventorypro.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehedieh.ventorypro.core.Qty
import com.mehedieh.ventorypro.data.repo.StockFlow
import com.mehedieh.ventorypro.ui.theme.Jakarta
import com.mehedieh.ventorypro.ui.theme.V
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/**
 * Stacked bar chart from the reference: per-day stacks (purchases, sales, returns, adjustments)
 * with soft bands connecting the layers and a percentage of the busiest day above each bar.
 */
@Composable
fun StockFlowChart(flow: StockFlow, modifier: Modifier = Modifier) {
    val c = V.colors
    val colors = listOf(c.chartLavender, c.chartMint, c.chartYellow, c.chartPink)
    val measurer = rememberTextMeasurer()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(flow) { progress.snapTo(0f); progress.animateTo(1f, tween(650)) }
    val maxTotal = flow.days.maxOfOrNull { it.total } ?: 0L
    val description = flow.days.joinToString("; ") {
        "${it.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())}: ${Qty.format(it.total)} units moved"
    }
    Box(modifier.fillMaxWidth().height(230.dp).semantics { contentDescription = "Stock flow chart. $description" }) {
        if (maxTotal == 0L) {
            Text("No stock movement in this period yet", style = MaterialTheme.typography.bodySmall, color = c.muted,
                modifier = Modifier.align(Alignment.Center))
        }
        Canvas(Modifier.fillMaxWidth().height(230.dp)) {
            val n = flow.days.size.coerceAtLeast(1)
            val labelH = 22.dp.toPx()
            val topPad = 22.dp.toPx()
            val chartH = size.height - labelH - topPad
            val slot = size.width / n
            val barW = (slot * 0.52f).coerceAtMost(44.dp.toPx())
            val gap = 3.dp.toPx()
            val radius = CornerRadius(4.dp.toPx())
            val p = progress.value
            // layer tops for each bar: cumulative heights
            val stacks = flow.days.map { d ->
                val parts = listOf(d.purchasedMilli, d.soldMilli, d.returnedMilli, d.adjustedMilli)
                val h = if (maxTotal == 0L) 0f else chartH * (d.total.toFloat() / maxTotal) * p
                val segs = parts.map { if (d.total == 0L) 0f else h * it / d.total }
                segs
            }
            // connecting bands between adjacent bars
            for (i in 0 until n - 1) {
                val x1 = slot * i + (slot + barW) / 2
                val x2 = slot * (i + 1) + (slot - barW) / 2
                var base1 = 0f; var base2 = 0f
                for (layer in 0 until 4) {
                    val t1 = base1 + stacks[i][layer]; val t2 = base2 + stacks[i + 1][layer]
                    if (t1 > 0f || t2 > 0f) {
                        val bottom = topPad + chartH
                        val path = Path().apply {
                            moveTo(x1, bottom - base1); lineTo(x1, bottom - t1); lineTo(x2, bottom - t2); lineTo(x2, bottom - base2); close()
                        }
                        drawPath(path, colors[layer].copy(alpha = 0.22f))
                    }
                    base1 = t1; base2 = t2
                }
            }
            flow.days.forEachIndexed { i, d ->
                val x = slot * i + (slot - barW) / 2
                var y = topPad + chartH
                stacks[i].forEachIndexed { layer, h ->
                    if (h > 0f) {
                        val hh = (h - gap).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(colors[layer], Offset(x, y - hh), Size(barW, hh), radius)
                        y -= hh + gap
                    }
                }
                if (maxTotal > 0 && d.total > 0) {
                    val pct = "${(d.total * 100 / maxTotal)}%"
                    drawLabel(measurer, pct, x + barW / 2, y - 16.dp.toPx(), c.text, 11f)
                }
                val day = d.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())
                drawLabel(measurer, day, x + barW / 2, size.height - 16.dp.toPx(), c.muted, 11f)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    m: TextMeasurer, text: String, cx: Float, top: Float, color: Color, sizeSp: Float,
) {
    val layout = m.measure(text, TextStyle(fontFamily = Jakarta, fontSize = sizeSp.sp, color = color))
    drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, top))
}
