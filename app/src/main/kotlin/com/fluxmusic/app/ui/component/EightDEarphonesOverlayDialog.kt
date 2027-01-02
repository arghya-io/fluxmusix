/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fluxmusic.app.R
import kotlinx.coroutines.launch

@Composable
fun EightDEarphonesOverlayDialog(
    onDismiss: () -> Unit,
) {
    val dropProgress = remember { Animatable(0f) }
    val cardScale = remember { Animatable(0.86f) }
    val cardAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            dropProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.52f,
                    stiffness = 140f,
                )
            )
        }
        launch {
            cardScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                )
            )
        }
        launch {
            cardAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            )
        }
    }

    val infinite = rememberInfiniteTransition(label = "eightD_earphones")
    val sway by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sway"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f * cardAlpha.value))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
        ) {
            // Falling 3D-shaded wired earphones dropping from the top edge
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .align(Alignment.TopCenter)
            ) {
                val p = dropProgress.value
                val w = size.width
                val h = size.height
                val yOffset = -h * (1f - p)

                val swayPx = sway * 14.dp.toPx() * p
                val topAnchorX = w * 0.48f
                val splitX = w * 0.47f + swayPx * 0.35f
                val splitY = yOffset + h * 0.28f

                val leftBudX = w * 0.31f + swayPx * 1.15f
                val leftBudY = yOffset + h * 0.68f
                val rightBudX = w * 0.66f - swayPx * 0.85f
                val rightBudY = yOffset + h * 0.82f

                // Main upper cord from top edge to Y-splitter
                val mainCord = Path().apply {
                    moveTo(topAnchorX, yOffset - 40f)
                    cubicTo(
                        topAnchorX - 18f, yOffset + h * 0.10f,
                        splitX + 12f, yOffset + h * 0.20f,
                        splitX, splitY
                    )
                }
                // Soft drop shadow for main cord
                drawPath(
                    path = mainCord,
                    color = Color.Black.copy(alpha = 0.35f),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = mainCord,
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFD5DCE4), Color(0xFFFFFFFF), Color(0xFFAEB8C4))
                    ),
                    style = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Left branch cord
                val leftCord = Path().apply {
                    moveTo(splitX, splitY)
                    cubicTo(
                        splitX - w * 0.14f, splitY + h * 0.14f,
                        leftBudX + w * 0.05f, leftBudY - h * 0.16f,
                        leftBudX, leftBudY - 22.dp.toPx()
                    )
                }
                drawPath(
                    path = leftCord,
                    color = Color.Black.copy(alpha = 0.32f),
                    style = Stroke(width = 5.6.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = leftCord,
                    brush = Brush.verticalGradient(listOf(Color(0xFFF6F8FA), Color(0xFFCBD4DF))),
                    style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Right branch cord
                val rightCord = Path().apply {
                    moveTo(splitX, splitY)
                    cubicTo(
                        splitX + w * 0.08f, splitY + h * 0.22f,
                        rightBudX - w * 0.05f, rightBudY - h * 0.18f,
                        rightBudX, rightBudY - 22.dp.toPx()
                    )
                }
                drawPath(
                    path = rightCord,
                    color = Color.Black.copy(alpha = 0.32f),
                    style = Stroke(width = 5.6.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = rightCord,
                    brush = Brush.verticalGradient(listOf(Color(0xFFF6F8FA), Color(0xFFCBD4DF))),
                    style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round)
                )

                // 3D Y-splitter sleeve
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFB8C2CE), Color(0xFFFFFFFF), Color(0xFF8C97A6)),
                        startX = splitX - 6.dp.toPx(),
                        endX = splitX + 6.dp.toPx(),
                    ),
                    topLeft = Offset(splitX - 5.dp.toPx(), splitY - 10.dp.toPx()),
                    size = Size(10.dp.toPx(), 20.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // Draw 3D-shaded Left & Right Earbuds
                drawThreeDEarbud(
                    center = Offset(leftBudX, leftBudY),
                    facingRight = true,
                    tiltDeg = 18f + sway * 7f,
                    glowColor = primaryColor.copy(alpha = 0.35f * pulse)
                )
                drawThreeDEarbud(
                    center = Offset(rightBudX, rightBudY),
                    facingRight = false,
                    tiltDeg = -20f - sway * 6f,
                    glowColor = tertiaryColor.copy(alpha = 0.35f * pulse)
                )
            }

            // Glassmorphic recommendation card centered below the dangling earbuds
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                border = BorderStroke(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            primaryColor.copy(alpha = pulse),
                            tertiaryColor.copy(alpha = pulse * 0.8f),
                            primaryColor.copy(alpha = 0.25f)
                        )
                    )
                ),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 110.dp, start = 26.dp, end = 26.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = cardScale.value
                        scaleY = cardScale.value
                        alpha = cardAlpha.value
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    primaryColor.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = primaryColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.waves),
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "8D SPATIAL AUDIO • BETA",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.4.sp,
                                color = primaryColor
                            )
                        }
                    }

                    Text(
                        text = "Earphones Recommended",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "We recommend using earphones while using this feature to experience the full 360° spatial movement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Got It",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawThreeDEarbud(
    center: Offset,
    facingRight: Boolean,
    tiltDeg: Float,
    glowColor: Color,
) {
    val dir = if (facingRight) 1f else -1f
    val stemW = 8.dp.toPx()
    val stemH = 26.dp.toPx()
    val headR = 13.dp.toPx()
    val tipR = 10.dp.toPx()

    rotate(degrees = tiltDeg, pivot = center) {
        // Subtle ambient spatial glow behind earbud
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowColor, Color.Transparent),
                center = center,
                radius = headR * 2.5f
            ),
            radius = headR * 2.5f,
            center = center
        )

        // Metallic strain relief collar at top of stem
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF8A95A5), Color(0xFFE4EAF1), Color(0xFF6B7686)),
                startX = center.x - stemW * 0.55f,
                endX = center.x + stemW * 0.55f,
            ),
            topLeft = Offset(center.x - stemW * 0.55f, center.y - stemH - 4.dp.toPx()),
            size = Size(stemW * 1.1f, 7.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )

        // 3D cylindrical stem
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFFC0CAD6), Color(0xFFFFFFFF), Color(0xFF98A4B3)),
                startX = center.x - stemW / 2f,
                endX = center.x + stemW / 2f,
            ),
            topLeft = Offset(center.x - stemW / 2f, center.y - stemH),
            size = Size(stemW, stemH + 4.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        // Main glossy 3D earbud housing
        val headCenter = Offset(center.x + dir * 5.dp.toPx(), center.y + 3.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFDCE3EC), Color(0xFF8E9AA8)),
                center = Offset(headCenter.x - dir * 3.dp.toPx(), headCenter.y - 4.dp.toPx()),
                radius = headR * 1.35f
            ),
            radius = headR,
            center = headCenter
        )

        // Silicone ear tip
        val tipCenter = Offset(headCenter.x + dir * 11.dp.toPx(), headCenter.y + 3.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF3F6FA), Color(0xFFC5CFD9), Color(0xFF7D8896)),
                center = Offset(tipCenter.x - dir * 2.dp.toPx(), tipCenter.y - 3.dp.toPx()),
                radius = tipR * 1.3f
            ),
            radius = tipR,
            center = tipCenter
        )

        // Tiny dark acoustic mesh accent on housing
        drawCircle(
            color = Color(0xFF2B323B).copy(alpha = 0.7f),
            radius = 2.2.dp.toPx(),
            center = Offset(headCenter.x - dir * 2.dp.toPx(), headCenter.y + 2.dp.toPx())
        )
    }
}
