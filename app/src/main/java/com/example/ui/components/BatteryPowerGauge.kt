package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import com.example.model.SmoothingMode
import com.example.ui.theme.LocalChargeLensColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BatteryPowerGauge(
    snapshot: BatterySnapshot,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalChargeLensColors.current
    val surfaceTrackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = extendedColors.chartGrid
    val ringDescription = stringResource(R.string.cd_battery_ring)

    val animatedProgress by animateFloatAsState(
        targetValue = (snapshot.levelPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "battery_ring_progress"
    )

    val primaryArcColor = when (snapshot.status) {
        ChargeState.CHARGING, ChargeState.FULL -> extendedColors.chargingAccent
        ChargeState.DISCHARGING -> extendedColors.dischargingAccent
        else -> MaterialTheme.colorScheme.outline
    }
    val secondaryArcColor = when (snapshot.status) {
        ChargeState.CHARGING, ChargeState.FULL -> extendedColors.chargingAccentSecondary
        ChargeState.DISCHARGING -> extendedColors.thermalWarning
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val statusIcon = when (snapshot.status) {
        ChargeState.CHARGING -> Icons.Filled.Bolt
        ChargeState.FULL -> Icons.Filled.BatteryFull
        ChargeState.DISCHARGING -> Icons.Filled.BatteryStd
        else -> Icons.Filled.BatteryChargingFull
    }

    val smoothingLabel = when (snapshot.smoothingMode) {
        SmoothingMode.AVERAGE_API -> stringResource(R.string.monitor_smoothing_average)
        SmoothingMode.MEDIAN_WINDOW -> stringResource(R.string.monitor_smoothing_median)
        SmoothingMode.RAW_APPROX -> stringResource(R.string.monitor_smoothing_raw_approx)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 280.dp)
            .aspectRatio(1f)
            .semantics { contentDescription = ringDescription },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)

            // Subtle ambient radial glow behind gauge
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryArcColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.48f
                ),
                radius = minDim * 0.48f,
                center = center
            )

            // Outer precision instrument tick ring (24 ticks)
            val outerTickR = minDim * 0.485f
            val innerTickR = minDim * 0.455f
            val majorInnerTickR = minDim * 0.440f
            val tickCount = 24
            for (i in 0 until tickCount) {
                val angleDeg = -90.0 + (i * 360.0 / tickCount)
                val angleRad = angleDeg * PI / 180.0
                val isMajor = i % 6 == 0
                val rIn = if (isMajor) majorInnerTickR else innerTickR
                val start = Offset(
                    x = center.x + (rIn * cos(angleRad)).toFloat(),
                    y = center.y + (rIn * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (outerTickR * cos(angleRad)).toFloat(),
                    y = center.y + (outerTickR * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = tickColor.copy(alpha = if (isMajor) 0.75f else 0.35f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Main gauge track & progress arc (270 degree open bottom dial)
            val strokeWidth = 14.dp.toPx()
            val arcRadius = minDim * 0.38f
            val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            val startAngle = 135f
            val maxSweep = 270f

            drawArc(
                color = surfaceTrackColor,
                startAngle = startAngle,
                sweepAngle = maxSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            val sweepAngle = maxSweep * animatedProgress
            if (sweepAngle > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to primaryArcColor,
                        0.5f to secondaryArcColor,
                        1.0f to primaryArcColor,
                        center = center
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }

        // Center Telemetry Readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            // Status badge
            Surface(
                shape = RoundedCornerShape(50),
                color = primaryArcColor.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = primaryArcColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = formatChargeState(snapshot.status),
                        style = MaterialTheme.typography.labelMedium,
                        color = primaryArcColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Large live Power (W, 1 decimal place)
            val powerPrefix = if (snapshot.isApproximate) {
                stringResource(R.string.monitor_power_approx_prefix)
            } else {
                ""
            }
            val formattedPower = String.format(Locale.US, "%s%.1f", powerPrefix, snapshot.powerW)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formattedPower,
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.monitor_power_unit),
                    style = MaterialTheme.typography.titleLarge,
                    color = primaryArcColor,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Battery percentage
            Text(
                text = "${snapshot.levelPercent}%",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Smoothing source micro-pill
            Box(
                modifier = Modifier
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = smoothingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
