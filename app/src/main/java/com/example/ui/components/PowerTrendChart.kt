package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.ChargingRepository
import com.example.model.PowerPoint
import com.example.ui.theme.LocalChargeLensColors
import java.util.Locale
import kotlin.math.max

/**
 * Hand-drawn Compose Canvas 10-minute power line chart (zero third-party chart libraries).
 */
@Composable
fun PowerTrendChart(
    points: List<PowerPoint>,
    isCharging: Boolean,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalChargeLensColors.current
    val lineColor = if (isCharging) {
        extendedColors.chargingAccent
    } else {
        extendedColors.dischargingAccent
    }
    val gridColor = extendedColors.chartGrid
    val chartCd = stringResource(R.string.cd_power_chart)
    val peakPowerW = points.maxOfOrNull { it.powerW } ?: 0.0
    val yMaxW = max(5.0, (peakPowerW * 1.15).let { kotlin.math.ceil(it / 5.0) * 5.0 })

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.monitor_chart_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (points.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lineColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = stringResource(R.string.monitor_chart_peak_format, peakPowerW),
                            style = MaterialTheme.typography.labelMedium,
                            color = lineColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.monitor_chart_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .semantics { contentDescription = chartCd }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val topPad = 8.dp.toPx()
                        val bottomPad = 6.dp.toPx()
                        val drawHeight = (h - topPad - bottomPad).coerceAtLeast(1f)

                        // Horizontal dashed gridlines at 0%, 50%, 100%
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        listOf(0f, 0.5f, 1f).forEach { fraction ->
                            val y = topPad + drawHeight * fraction
                            drawLine(
                                color = gridColor.copy(alpha = 0.5f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }

                        val latestTs = points.last().timestampMs
                        val earliestTs = latestTs - ChargingRepository.TEN_MINUTES_MS
                        val spanMs = (latestTs - earliestTs).coerceAtLeast(1L).toFloat()

                        val coords = points.map { pt ->
                            val xNorm = ((pt.timestampMs - earliestTs).toFloat() / spanMs).coerceIn(0f, 1f)
                            val yNorm = (pt.powerW / yMaxW).toFloat().coerceIn(0f, 1f)
                            Offset(
                                x = xNorm * w,
                                y = topPad + drawHeight * (1f - yNorm)
                            )
                        }

                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                lineTo(coords[i].x, coords[i].y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, h - bottomPad)
                            lineTo(coords.first().x, h - bottomPad)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = 0.28f),
                                    Color.Transparent
                                ),
                                startY = topPad,
                                endY = h
                            )
                        )

                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // Glowing active endpoint dot
                        val lastPt = coords.last()
                        drawCircle(
                            color = lineColor.copy(alpha = 0.28f),
                            radius = 7.dp.toPx(),
                            center = lastPt
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 3.5.dp.toPx(),
                            center = lastPt
                        )
                    }

                    // Top-left scale indicator
                    Text(
                        text = String.format(Locale.US, "%.0f W", yMaxW),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.monitor_chart_axis_start),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.monitor_chart_axis_now),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
