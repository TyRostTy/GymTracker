package com.gymtracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun StatCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    icon: ImageVector,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SimpleLineChart(
    data: List<Pair<Long, Float>>,
    modifier: Modifier = Modifier,
    lineColor: Color = Color(0xFFFF7A1A),
    dotColor: Color = Color(0xFFFF7A1A)
) {
    if (data.size < 2) {
        Box(modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            Text("Not enough data yet", color = Color.Gray)
        }
        return
    }
    val minX = data.minOf { it.first }.toFloat()
    val maxX = data.maxOf { it.first }.toFloat()
    val minY = data.minOf { it.second }
    val maxY = data.maxOf { it.second }
    val yPad = if (maxY == minY) 1f else 0f

    Canvas(modifier = modifier.fillMaxWidth().height(160.dp)) {
        val w = size.width
        val h = size.height
        val xRange = if (maxX > minX) maxX - minX else 1f
        val yRange = if (maxY > minY) maxY - minY + yPad else 1f

        // Grid lines
        repeat(4) { i ->
            val y = h * (i + 1) / 5f
            drawLine(Color.Gray.copy(alpha = 0.2f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }

        // Area fill
        val fillPath = Path()
        data.forEachIndexed { idx, (x, y) ->
            val cx = ((x - minX) / xRange) * w
            val cy = h - ((y - minY) / yRange) * h
            if (idx == 0) fillPath.moveTo(cx, cy) else fillPath.lineTo(cx, cy)
        }
        fillPath.lineTo(((data.last().first - minX) / xRange) * w, h)
        fillPath.lineTo(((data.first().first - minX) / xRange) * w, h)
        fillPath.close()
        drawPath(fillPath, lineColor.copy(alpha = 0.15f))

        // Line
        val linePath = Path()
        data.forEachIndexed { idx, (x, y) ->
            val cx = ((x - minX) / xRange) * w
            val cy = h - ((y - minY) / yRange) * h
            if (idx == 0) linePath.moveTo(cx, cy) else linePath.lineTo(cx, cy)
        }
        drawPath(linePath, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Dots
        data.forEach { (x, y) ->
            val cx = ((x - minX) / xRange) * w
            val cy = h - ((y - minY) / yRange) * h
            drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(cx, cy))
            drawCircle(dotColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
        }
    }
}
