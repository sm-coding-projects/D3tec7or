package com.mitra.d3tec7or.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.ui.components.severityColor
import com.mitra.d3tec7or.ui.theme.OutlineDim
import com.mitra.d3tec7or.ui.theme.riskColor

/**
 * The live risk gauge: a 270° arc filled proportionally to the 0–100 score,
 * colored by severity (lime / amber / red — see ui/theme/Color.kt).
 */
@Composable
fun RiskDial(
    score: Int,
    severity: Severity,
    modifier: Modifier = Modifier
) {
    val sweep by animateFloatAsState(
        targetValue = score / 100f * SWEEP_DEGREES,
        animationSpec = tween(durationMillis = 600),
        label = "riskSweep"
    )
    val dialColor = riskColor(score)
    val strokeWidth = with(LocalDensity.current) { 16.dp.toPx() }

    Box(modifier = modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = strokeWidth / 2
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = OutlineDim,
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_DEGREES,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = dialColor,
                startAngle = START_ANGLE,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.displayLarge,
                color = dialColor
            )
            Text(
                text = "RISK / 100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = severity.name,
                style = MaterialTheme.typography.titleLarge,
                color = severityColor(severity)
            )
        }
    }
}

private const val START_ANGLE = 135f
private const val SWEEP_DEGREES = 270f
