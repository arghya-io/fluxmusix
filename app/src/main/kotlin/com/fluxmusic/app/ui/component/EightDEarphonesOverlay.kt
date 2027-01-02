package com.fluxmusic.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.fluxmusic.app.R
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EightDEarphonesOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // The overlay draws its own scrim, so the platform dim is disabled.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }

        OverlayContent(onDismiss)
    }
}

@Composable
private fun OverlayContent(onDismiss: () -> Unit) {
    val drop = remember { Animatable(0f) }
    val kick = remember { Animatable(1f) }
    val scrim = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardScale = remember { Animatable(0.88f) }

    LaunchedEffect(Unit) {
        launch { scrim.animateTo(1f, tween(260)) }
        launch { drop.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 85f)) }
        launch { kick.animateTo(0f, spring(dampingRatio = 0.16f, stiffness = 38f)) }
        delay(160)
        launch { cardAlpha.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
        launch {
            cardScale.animateTo(
                1f,
                spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
            )
        }
    }

    // Different periods and start offsets keep the two buds out of phase.
    val transition = rememberInfiniteTransition(label = "pendulum")
    val leftSway = transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "left_sway",
    )
    val rightSway = transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2950, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(1100, StartOffsetType.FastForward),
        ),
        label = "right_sway",
    )

    var cardBounds by remember { mutableStateOf(Rect.Zero) }
    val accent = MaterialTheme.colorScheme.primary
    val paths = remember { CablePaths() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f * scrim.value))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        // Short screens (landscape, split screen) keep the card and drop the earphones.
        val showEarphones = maxHeight >= 600.dp

        RecommendationCard(
            onDismiss = onDismiss,
            modifier = Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(
                    top = if (showEarphones) 120.dp else 16.dp,
                    bottom = 16.dp,
                    start = 24.dp,
                    end = 24.dp,
                )
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .onGloballyPositioned { cardBounds = it.boundsInParent() }
                .graphicsLayer {
                    alpha = cardAlpha.value
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                },
        )

        // Drawn above the card so the buds frame its top edge. Canvas ignores touches.
        if (showEarphones) {
            Canvas(Modifier.fillMaxSize()) {
                if (cardBounds == Rect.Zero) return@Canvas

                val yOff = -(cardBounds.top + 90.dp.toPx()) * (1f - drop.value)
                val l = leftSway.value
                val r = rightSway.value
                val swing = kick.value

                val leftAngle = l * 4.5f + swing * 14f
                val rightAngle = r * 5.5f - swing * 12f

                val leftEnd = Offset(
                    cardBounds.left + 20.dp.toPx() + l * 4.dp.toPx(),
                    cardBounds.top - 24.dp.toPx() + yOff,
                )
                val rightEnd = Offset(
                    cardBounds.right - 18.dp.toPx() + r * 5.dp.toPx(),
                    cardBounds.top + 16.dp.toPx() + yOff,
                )
                val split = Offset(
                    size.width / 2f + (l + r) * 2.dp.toPx(),
                    cardBounds.top * 0.48f + yOff,
                )

                paths.main.apply {
                    reset()
                    moveTo(size.width / 2f - 6.dp.toPx(), -220.dp.toPx() + yOff)
                    cubicTo(
                        size.width / 2f + 16.dp.toPx(), split.y * 0.25f,
                        split.x - 14.dp.toPx(), split.y * 0.65f,
                        split.x, split.y,
                    )
                }
                paths.left.branch(split, leftEnd, leftAngle, 80.dp.toPx())
                paths.right.branch(split, rightEnd, rightAngle, 110.dp.toPx())

                drawCable(paths.main, 5.dp.toPx())
                drawCable(paths.left, 3.6.dp.toPx())
                drawCable(paths.right, 3.6.dp.toPx())
                drawSplitter(split, accent)

                drawEarbud(leftEnd, leftAngle, side = 1f, accent = accent)
                drawEarbud(rightEnd, rightAngle, side = -1f, accent = accent)
            }
        }
    }
}

private class CablePaths {
    val main = Path()
    val left = Path()
    val right = Path()
}

/** Cable from the splitter to a bud, arriving in line with the tilted stem. */
private fun Path.branch(from: Offset, to: Offset, angleDeg: Float, hang: Float) {
    val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
    reset()
    moveTo(from.x, from.y)
    cubicTo(
        from.x + (to.x - from.x) * 0.6f, from.y + (to.y - from.y) * 0.08f,
        to.x + sin(rad) * hang, to.y - cos(rad) * hang,
        to.x, to.y,
    )
}

/** Layered strokes: soft shadow, dark rim, body, specular line. */
private fun DrawScope.drawCable(path: Path, width: Float) {
    fun stroke(w: Float) = Stroke(width = w, cap = StrokeCap.Round)

    translate(left = 5.dp.toPx(), top = 8.dp.toPx()) {
        drawPath(path, Color.Black.copy(alpha = 0.10f), style = stroke(width * 2.4f))
        drawPath(path, Color.Black.copy(alpha = 0.18f), style = stroke(width * 1.3f))
    }
    drawPath(path, Color(0xFF8793AA), style = stroke(width))
    translate(left = -width * 0.08f) {
        drawPath(path, Color(0xFFE3E9F3), style = stroke(width * 0.72f))
    }
    translate(left = -width * 0.18f) {
        drawPath(path, Color.White, style = stroke(width * 0.22f))
    }
}

private fun DrawScope.drawSplitter(center: Offset, accent: Color) {
    val w = 11.dp.toPx()
    val h = 28.dp.toPx()
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    val radius = CornerRadius(w / 2f)

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = topLeft + Offset(4.dp.toPx(), 6.dp.toPx()),
        size = Size(w, h),
        cornerRadius = radius,
    )
    drawRoundRect(
        brush = metal(topLeft.x, topLeft.x + w),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = radius,
    )
    drawRect(
        color = accent,
        topLeft = Offset(topLeft.x, center.y - 1.5.dp.toPx()),
        size = Size(w, 3.dp.toPx()),
    )
}

private fun metal(startX: Float, endX: Float) = Brush.linearGradient(
    colors = listOf(Color(0xFF7D89A0), Color.White, Color(0xFFAFBACD), Color(0xFF5F6B82)),
    start = Offset(startX, 0f),
    end = Offset(endX, 0f),
)

/**
 * [top] is where the cable enters the stem. [side] is 1 for the left bud and
 * -1 for the right, so both ear tips angle inward.
 */
private fun DrawScope.drawEarbud(top: Offset, angleDeg: Float, side: Float, accent: Color) {
    val x = top.x
    val y = top.y
    val head = Offset(x + side * 3.dp.toPx(), y + 38.dp.toPx())

    rotate(degrees = angleDeg, pivot = top) {
        val glowRadius = 44.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.34f), Color.Transparent),
                center = head,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = head,
        )

        // Angled ear tip, drawn first so the housing overlaps its base.
        rotate(degrees = -28f * side, pivot = head) {
            val nozzleX = head.x + side * 11.dp.toPx()
            drawRoundRect(
                brush = metal(head.x - 10.dp.toPx(), head.x + 18.dp.toPx()),
                topLeft = Offset(nozzleX - 5.dp.toPx(), head.y - 6.dp.toPx()),
                size = Size(10.dp.toPx(), 12.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            val tipTopLeft = Offset(
                head.x + side * 17.dp.toPx() - 6.dp.toPx(),
                head.y - 10.dp.toPx(),
            )
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFD5DDEA), Color(0xFF7E8AA2)),
                    center = tipTopLeft + Offset(4.dp.toPx(), 6.dp.toPx()),
                    radius = 14.dp.toPx(),
                ),
                topLeft = tipTopLeft,
                size = Size(12.dp.toPx(), 20.dp.toPx()),
            )
        }

        // Tapered stem
        val stem = Path().apply {
            moveTo(x - 2.5.dp.toPx(), y)
            lineTo(x + 2.5.dp.toPx(), y)
            lineTo(x + 5.dp.toPx(), y + 34.dp.toPx())
            lineTo(x - 5.dp.toPx(), y + 34.dp.toPx())
            close()
        }
        drawPath(stem, metal(x - 5.dp.toPx(), x + 5.dp.toPx()))

        // Housing
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color(0xFFDCE3EF), Color(0xFF7F8BA3)),
                center = head + Offset(-4.dp.toPx(), -5.dp.toPx()),
                radius = 20.dp.toPx(),
            ),
            radius = 14.dp.toPx(),
            center = head,
        )

        // Accent ring and grille
        drawCircle(
            color = accent,
            radius = 7.dp.toPx(),
            center = head,
            style = Stroke(1.6.dp.toPx()),
        )
        drawCircle(Color(0xFF263048), radius = 3.dp.toPx(), center = head)

        // Specular glint
        drawCircle(
            color = Color.White,
            radius = 2.dp.toPx(),
            center = head + Offset(-6.dp.toPx(), -8.dp.toPx()),
        )

        // Stem collar
        drawRoundRect(
            color = accent,
            topLeft = Offset(x - 3.5.dp.toPx(), y),
            size = Size(7.dp.toPx(), 5.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )
    }
}

@Composable
private fun RecommendationCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(30.dp)

    Box(
        modifier = modifier
            .shadow(24.dp, shape)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF7213056), Color(0xFA141C33), Color(0xFC0F1628)),
                ),
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        accent.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.04f),
                        accent.copy(alpha = 0.55f),
                    ),
                ),
                shape = shape,
            )
            // Consumes taps so touching the card does not dismiss.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.waves),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "8D SPATIAL AUDIO • BETA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = accent,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Earphones Recommended",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = 34.sp,
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "We recommend using earphones while using this feature to experience the full 360° spatial movement.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                lineHeight = 21.sp,
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Text(
                    text = "Got It",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
