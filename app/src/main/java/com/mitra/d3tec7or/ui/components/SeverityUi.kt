package com.mitra.d3tec7or.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.ui.theme.CautionAmber
import com.mitra.d3tec7or.ui.theme.DangerRed
import com.mitra.d3tec7or.ui.theme.OnAccentDark
import com.mitra.d3tec7or.ui.theme.OnDangerLight
import com.mitra.d3tec7or.ui.theme.SafeLime

fun severityColor(severity: Severity): Color = when (severity) {
    Severity.SAFE -> SafeLime
    Severity.CAUTION -> CautionAmber
    Severity.DANGER -> DangerRed
}

fun onSeverityColor(severity: Severity): Color = when (severity) {
    Severity.DANGER -> OnDangerLight
    else -> OnAccentDark
}

@Composable
fun SeverityBadge(severity: Severity, modifier: Modifier = Modifier) {
    Text(
        text = severity.name,
        style = MaterialTheme.typography.labelMedium,
        color = onSeverityColor(severity),
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(severityColor(severity))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
