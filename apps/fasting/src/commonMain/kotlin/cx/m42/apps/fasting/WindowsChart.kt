package cx.m42.apps.fasting

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cx.m42.superizer.kit.Kit
import cx.m42.superizer.kit.Text
import cx.m42.superizer.kit.palette
import cx.m42.superizer.kit.textStyles
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The week's eating windows drawn the way sleep is (D703): a column a day, the hours of the day going
 * down. The frame is the window wanted; the fill is the window as eaten — red past the plan, with a
 * line across where the plan ended (Q303). Dots are the «Поел». Today's column fills up to now.
 */
@Composable
internal fun WindowsChart(
    week: Week,
    now: Long,
    offset: (Long) -> Long,
    strings: FastingStrings,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
) {
    val (from, to) = hourRange(week, offset)
    val ticks = (0..3).map { from + (to - from) * it / 3f }
    val brand = Kit.palette.brand
    val red = Kit.colors.destructive
    val line = Kit.colors.border
    val muted = Kit.colors.muted
    val dot = Kit.colors.background
    val foreground = Kit.colors.foreground
    val caption = Kit.textStyles.caption.copy(fontFeatureSettings = "tnum")
    val labelWidth = 40.dp

    Column(modifier.semantics { contentDescription = strings.windowsChart }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(labelWidth).height(height), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                ticks.forEach { Text(clock(it), style = caption, color = Kit.colors.mutedForeground) }
            }
            Canvas(Modifier.weight(1f).height(height)) {
                val pad = 8.dp.toPx()
                val top = pad
                val bottom = size.height - pad
                fun y(hour: Float) = top + (bottom - top) * ((hour - from) / (to - from)).coerceIn(0f, 1f)
                for (i in 0..3) {
                    val ly = top + (bottom - top) * i / 3
                    drawLine(line, Offset(0f, ly), Offset(size.width, ly), 1.dp.toPx())
                }
                val slot = size.width / week.days.size
                val bar = (slot * 0.55f).coerceAtMost(26.dp.toPx())
                val radius = CornerRadius(6.dp.toPx())
                week.days.forEachIndexed { i, dayNumber ->
                    val x = slot * i + (slot - bar) / 2
                    if (i == week.days.lastIndex) {
                        drawRoundRect(muted, Offset(slot * i + 2.dp.toPx(), 0f), Size(slot - 4.dp.toPx(), size.height), CornerRadius(8.dp.toPx()), alpha = 0.6f)
                    }
                    val day = week.entries[i] ?: return@forEachIndexed
                    fun h(t: Long) = hourOf(t, offset(t), dayNumber)
                    val start = y(h(day.start))
                    val planEnd = y(h(day.plannedEnd))
                    val filledTo = minOf(now, day.plannedEnd)
                    // The plan: a soft frame.
                    drawRoundRect(brand, Offset(x, start), Size(bar, planEnd - start), radius, alpha = 0.14f)
                    drawRoundRect(brand, Offset(x, start), Size(bar, planEnd - start), radius, style = Stroke(1.5.dp.toPx()), alpha = 0.55f)
                    // What of it has passed.
                    if (filledTo > day.start) {
                        drawRoundRect(brand, Offset(x, start), Size(bar, y(h(filledTo)) - start), radius)
                    }
                    // Eaten past the plan, and where the plan ended.
                    if (day.overrun) {
                        val overEnd = y(h(day.lastMeal))
                        drawRoundRect(red, Offset(x, planEnd - radius.y), Size(bar, overEnd - planEnd + radius.y), radius)
                        drawLine(
                            foreground, Offset(x - 4.dp.toPx(), planEnd), Offset(x + bar + 4.dp.toPx(), planEnd), 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                        )
                    }
                    for (meal in day.meals) {
                        val c = Offset(x + bar / 2, y(h(meal)))
                        drawCircle(dot, 3.5.dp.toPx(), c)
                        drawCircle(if (meal > day.plannedEnd) red else brand, 3.5.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("", Modifier.width(labelWidth), style = caption)
            Row(Modifier.weight(1f)) {
                week.days.forEachIndexed { i, day ->
                    Text(
                        strings.weekdays[weekday(day)],
                        Modifier.weight(1f),
                        style = if (i == week.days.lastIndex) caption.copy(fontWeight = FontWeight.SemiBold) else caption,
                        color = if (i == week.days.lastIndex) Kit.colors.foreground else Kit.colors.mutedForeground,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The hours the chart spans: the week's windows with an hour around, at least nine, a multiple of three; 8–20 with none. */
internal fun hourRange(week: Week, offset: (Long) -> Long): Pair<Float, Float> {
    val spans = week.days.zip(week.entries).mapNotNull { (n, d) ->
        d?.let { hourOf(it.start, offset(it.start), n) to hourOf(it.actualEnd, offset(it.actualEnd), n) }
    }
    if (spans.isEmpty()) return 8f to 20f
    var from = floor(spans.minOf { it.first } - 1).coerceAtLeast(0f)
    var to = ceil(spans.maxOf { it.second } + 1)
    if (to - from < 9) {
        from = floor((from + to) / 2 - 4.5f).coerceAtLeast(0f)
        to = from + 9
    }
    // Three steps of whole hours between the four lines of the scale.
    to += (3 - (to - from).toInt() % 3) % 3
    return from to to
}

/** "08:00"; past midnight the next day's clock. */
private fun clock(hour: Float): String {
    val minutes = (hour * 60).toInt()
    val h = (minutes / 60).mod(24)
    val m = minutes % 60
    return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
}
