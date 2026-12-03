package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutInk
import com.example.ui.theme.ScoutRed
import com.example.ui.theme.StatusAlpa
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusIzin
import com.example.ui.theme.StatusSakit
import kotlin.math.cos
import kotlin.math.sin

data class ChartSeriesItem(
    val label: String,
    val value: Float,
    val color: Color
)

@Composable
fun AttendanceTrendLineChart(
    points: List<Pair<String, Float>>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val w = size.width
            val h = size.height
            val stepX = if (points.size <= 1) w else w / (points.size - 1).toFloat()

            // Horizontal reference lines (0, 50, 100%)
            listOf(0.2f, 0.5f, 0.85f).forEach { frac ->
                val y = h * frac
                drawLine(
                    color = Color(0xFFE7DFD3),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 2f
                )
            }

            val coords = points.mapIndexed { idx, (_, pct) ->
                val clamped = (pct / 100f).coerceIn(0f, 1f)
                val x = if (points.size == 1) w / 2f else idx * stepX
                val y = h - (clamped * (h - 24f)) - 12f
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(coords.first().x, h)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(ScoutRed.copy(alpha = 0.28f), ScoutRed.copy(alpha = 0.02f))
                    )
                )
                for (i in 0 until coords.size - 1) {
                    drawLine(
                        color = ScoutRed,
                        start = coords[i],
                        end = coords[i + 1],
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            coords.forEach { pt ->
                drawCircle(color = Color.White, radius = 9f, center = pt)
                drawCircle(color = ScoutRed, radius = 6f, center = pt)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { (label, pct) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${pct.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ScoutRed
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun DonutBreakdownChart(
    items: List<ChartSeriesItem>,
    centerLabel: String,
    centerValue: String,
    modifier: Modifier = Modifier
) {
    val total = items.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(124.dp)) {
                var startAngle = -90f
                val strokeWidth = 24f
                items.forEach { item ->
                    val sweep = (item.value / total) * 360f
                    if (sweep > 0f) {
                        drawArc(
                            color = item.color,
                            startAngle = startAngle,
                            sweepAngle = sweep - 2f.coerceAtMost(sweep),
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                    }
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = centerValue,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEach { item ->
                val pct = ((item.value / total) * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(item.color)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${item.value.toInt()} ($pct%)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun HorizontalBarChart(
    items: List<ChartSeriesItem>,
    maxValue: Float = 100f,
    valueSuffix: String = "%",
    modifier: Modifier = Modifier
) {
    val safeMax = maxValue.coerceAtLeast(1f)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { item ->
            val ratio = (item.value / safeMax).coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${item.value.toInt()}$valueSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = item.color
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = Color(0xFFEAE0CE),
                        size = size,
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = item.color,
                        size = Size(size.width * ratio, size.height),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }
        }
    }
}

@Composable
fun ScoutSymbolIllustration(
    symbolHint: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFFAF3E6)),
        contentAlignment = Alignment.Center
    ) {
        when {
            symbolHint.startsWith("SEMAPHORE_") -> {
                val letter = symbolHint.removePrefix("SEMAPHORE_")
                Canvas(modifier = Modifier.size(96.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height * 0.45f
                    // Scout figure
                    drawCircle(color = ScoutInk, radius = 10f, center = Offset(cx, cy - 20f))
                    drawLine(
                        color = ScoutInk,
                        start = Offset(cx, cy - 8f),
                        end = Offset(cx, cy + 28f),
                        strokeWidth = 8f,
                        cap = StrokeCap.Round
                    )
                    // Left & Right arm angles (in degrees from +X)
                    val (rightDeg, leftDeg) = when (letter) {
                        "A" -> 135.0 to 90.0
                        "B" -> 180.0 to 90.0
                        "C" -> 225.0 to 90.0
                        "D" -> 270.0 to 90.0
                        else -> 135.0 to 45.0
                    }
                    val armLen = 36f
                    val rEnd = Offset(
                        cx + (armLen * cos(Math.toRadians(rightDeg))).toFloat(),
                        cy + (armLen * sin(Math.toRadians(rightDeg))).toFloat()
                    )
                    val lEnd = Offset(
                        cx + (armLen * cos(Math.toRadians(leftDeg))).toFloat(),
                        cy + (armLen * sin(Math.toRadians(leftDeg))).toFloat()
                    )
                    drawLine(ScoutInk, Offset(cx, cy), rEnd, strokeWidth = 6f, cap = StrokeCap.Round)
                    drawLine(ScoutInk, Offset(cx, cy), lEnd, strokeWidth = 6f, cap = StrokeCap.Round)
                    drawRect(ScoutRed, topLeft = rEnd - Offset(10f, 10f), size = Size(20f, 16f))
                    drawRect(ScoutGold, topLeft = lEnd - Offset(10f, 10f), size = Size(20f, 16f))
                }
            }
            symbolHint.startsWith("MORSE:") -> {
                val code = symbolHint.removePrefix("MORSE:")
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "ISYRAT MORSE",
                        style = MaterialTheme.typography.labelSmall,
                        color = ScoutRed
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = code,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = ScoutInk
                    )
                }
            }
            symbolHint.startsWith("SANDI:") -> {
                val code = symbolHint.removePrefix("SANDI:")
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "SANDI ANGKA",
                        style = MaterialTheme.typography.labelSmall,
                        color = ScoutGold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = code,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = ScoutInk
                    )
                }
            }
        }
    }
}

fun statusColor(status: String): Color = when (status.uppercase()) {
    "HADIR" -> StatusHadir
    "IZIN" -> StatusIzin
    "SAKIT" -> StatusSakit
    else -> StatusAlpa
}
