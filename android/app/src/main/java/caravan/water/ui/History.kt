package caravan.water.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import caravan.water.meter.DayUsage
import caravan.water.meter.Reading
import caravan.water.meter.UsageHistory
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val Bar = Color(0xFF2B8FBF)        // validated: passes the palette checks on white
private val BarSelected = Color(0xFF155E7E)
private val Gridline = Color(0xFFE3EBEE)

/** The History tab. [days] is oldest first and ends today. */
@Composable
fun HistoryScreen(days: List<DayUsage>, reading: Reading?, modifier: Modifier = Modifier) {
    val unit = reading?.unit ?: "L"
    val week = days.takeLast(7)
    val average = UsageHistory.average(week)
    val today = days.lastOrNull()?.date
    var selected by remember(days) { mutableStateOf(days.lastIndex) }

    Column(
        modifier
            .fillMaxSize()
            .background(Palette.Ground)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp)) {
            Text("History", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
            Text("Water used per day", fontSize = 13.sp, color = Palette.Muted)
        }

        // Headline: the 7-day average, and what it means for the tank.
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Palette.Card)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Average, last 7 days", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Palette.Muted)
            Text(
                if (average == null) "–" else "${average.roundToInt()} $unit/day",
                fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, color = Palette.Ink,
            )
            val daysLeft = if (average != null && average >= 1 && reading != null && !reading.consumptionOnly) {
                reading.remaining / average
            } else null
            Text(
                when {
                    average == null -> "No readings yet. The app reads the meter every hour."
                    daysLeft != null -> "About ${daysLeft.roundToInt()} days of water left at this rate"
                    else -> "Less than 1 $unit a day"
                },
                fontSize = 15.sp, color = Palette.Muted,
            )
        }

        // Chart: one series, so one hue, no legend; a quiet baseline; labels only where they help.
        Column(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Palette.Card)
                .padding(20.dp),
        ) {
            val sel = days.getOrNull(selected)
            Text(
                if (sel == null) "" else "${dayName(sel.date, today)} · ${if (sel.hasData) "${sel.litres} $unit" else "no reading"}",
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink,
            )
            Text("Tap a bar for its day", fontSize = 12.sp, color = Color(0xFF5A7079))
            Spacer(Modifier.height(16.dp))
            BarChart(days, selected, onSelect = { selected = it }, unit = unit)
        }

        // The table view of the same numbers, newest first.
        Column(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Palette.Card)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            days.asReversed().forEachIndexed { i, d ->
                if (i > 0) HorizontalDivider(color = Gridline)
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dayName(d.date, today), fontSize = 15.sp, color = Palette.Ink, modifier = Modifier.weight(1f))
                    Text(
                        if (d.hasData) "${d.litres} $unit" else "no reading",
                        fontSize = 15.sp,
                        fontWeight = if (d.hasData) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (d.hasData) Palette.Ink else Color(0xFF5A7079),
                    )
                }
            }
        }
    }
}

@Composable
private fun BarChart(days: List<DayUsage>, selected: Int, onSelect: (Int) -> Unit, unit: String) {
    val max = (days.maxOfOrNull { it.litres } ?: 0).coerceAtLeast(1)
    val maxIndex = days.indexOfFirst { it.litres == max && it.hasData }
    val last = days.lastIndex
    Column {
        // Direct labels on the highest day and on today only.
        Row(Modifier.fillMaxWidth().height(18.dp)) {
            days.forEachIndexed { i, d ->
                Text(
                    if ((i == maxIndex || i == last) && d.hasData) "${d.litres}" else "",
                    fontSize = 11.sp, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(160.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                drawLine(Gridline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                val slot = size.width / days.size
                val gap = 2.dp.toPx()
                val barW = (slot - gap).coerceAtMost(24.dp.toPx())
                days.forEachIndexed { i, d ->
                    if (!d.hasData || d.litres == 0L) return@forEachIndexed
                    val h = size.height * d.litres / max
                    val x = i * slot + (slot - barW) / 2
                    roundedTopBar(x, size.height - h, barW, h, 4.dp.toPx(), if (i == selected) BarSelected else Bar)
                }
            }
            // Touch targets: the whole column of each day, wider than its bar.
            Row(Modifier.fillMaxSize()) {
                days.forEachIndexed { i, d ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(i) }
                            .semantics {
                                contentDescription =
                                    "${d.date}: ${if (d.hasData) "${d.litres} $unit" else "no reading"}"
                            },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            days.forEachIndexed { i, d ->
                Text(
                    d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    fontSize = 11.sp,
                    fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (i == selected) Palette.Ink else Color(0xFF5A7079),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** A bar with 4dp rounded corners on top and a square end on the baseline. */
private fun DrawScope.roundedTopBar(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) {
    val radius = r.coerceAtMost(h).coerceAtMost(w / 2)
    val path = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = x, top = y, right = x + w, bottom = y + h,
                topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
            ),
        )
    }
    drawPath(path, color)
}

private fun dayName(date: LocalDate, today: LocalDate?): String = when (date) {
    today -> "Today"
    today?.minusDays(1) -> "Yesterday"
    else -> "${date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${date.dayOfMonth} " +
        date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
}
