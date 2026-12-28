/*
 * Velune - by Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.ui.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun FluxMusixLoader(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color? = null,
) {
    val start = color ?: MaterialTheme.colorScheme.primary
    val end = color ?: MaterialTheme.colorScheme.tertiary
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "phase",
    )
    Canvas(modifier.size(size)) {
        val gap = this.size.width / 5
        repeat(5) { i ->
            val h = this.size.height * (0.25f + 0.55f * (sin(phase - i * 0.8f) + 1f) / 2f)
            val x = gap * (i + 0.5f)
            drawLine(
                color = lerp(start, end, i / 4f),
                start = Offset(x, center.y - h / 2),
                end = Offset(x, center.y + h / 2),
                strokeWidth = gap * 0.55f,
                cap = StrokeCap.Round,
            )
        }
    }
}
