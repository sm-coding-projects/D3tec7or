package com.mitra.d3tec7or.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.mitra.d3tec7or.ui.theme.CautionAmber
import com.mitra.d3tec7or.ui.theme.HazardStripeDark

/** The diagonal amber/black warning stripe from the brand's hazard motif. */
@Composable
fun HazardTape(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        drawRect(color = HazardStripeDark)
        val stripeWidth = size.height * 1.2f
        val step = stripeWidth * 2f
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(
                color = CautionAmber,
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = stripeWidth,
                cap = StrokeCap.Butt
            )
            x += step
        }
    }
}
