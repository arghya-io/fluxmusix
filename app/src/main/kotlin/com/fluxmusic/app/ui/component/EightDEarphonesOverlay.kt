package com.fluxmusic.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Full-screen 8D Spatial Audio recommendation overlay.
 * Features smooth intro & outro animations, 4-second auto-dismiss, a fixed centered card,
 * and interactive stretchable 3D-shaded wired earphones (Verlet Y-cable physics).
 */
@Composable
fun EightDEarphonesOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    var requestDismiss by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { requestDismiss = true },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }

        OverlayContent(
            externalDismissRequest = requestDismiss,
            onFinishDismiss = onDismiss,
        )
    }
}

private class CableNode(var x: Float, var y: Float, vx: Float = 0f, vy: Float = 0f) {
    var oldX: Float = x - vx
    var oldY: Float = y - vy
}

private data class CableEdge(val a: Int, val b: Int, val restLength: Float)

@Composable
private fun OverlayContent(
    externalDismissRequest: Boolean,
    onFinishDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val scrim = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardScale = remember { Animatable(0.86f) }
    val cardTranslateY = remember { Animatable(40f) } // in dp
    val earphoneExitProgress = remember { Animatable(0f) } // 0 = hanging, 1 = retracted up

    var isExiting by remember { mutableStateOf(false) }
    var isUserDragging by remember { mutableStateOf(false) }

    fun triggerSmoothDismiss() {
        if (isExiting) return
        isExiting = true
        scope.launch {
            val jobs = listOf(
                launch {
                    cardAlpha.animateTo(0f, tween(280, easing = FastOutLinearInEasing))
                },
                launch {
                    cardScale.animateTo(0.88f, tween(280, easing = FastOutLinearInEasing))
                },
                launch {
                    cardTranslateY.animateTo(32f, tween(280, easing = FastOutLinearInEasing))
                },
                launch {
                    earphoneExitProgress.animateTo(1f, tween(320, easing = FastOutLinearInEasing))
                },
                launch {
                    scrim.animateTo(0f, tween(320, easing = FastOutLinearInEasing))
                },
            )
            jobs.joinAll()
            onFinishDismiss()
        }
    }

    LaunchedEffect(externalDismissRequest) {
        if (externalDismissRequest) {
            triggerSmoothDismiss()
        }
    }

    // Smooth Intro Animation
    LaunchedEffect(Unit) {
        launch { scrim.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
        delay(80)
        launch { cardAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
        launch {
            cardTranslateY.animateTo(
                0f,
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
            )
        }
        launch {
            cardScale.animateTo(
                1f,
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
            )
        }
    }

    // Auto-dismiss smoothly after 4 seconds (waits briefly if user is actively dragging the earphones)
    LaunchedEffect(Unit) {
        delay(4000L)
        while (isUserDragging) {
            delay(200L)
        }
        triggerSmoothDismiss()
    }

    var cardBounds by remember { mutableStateOf(Rect.Zero) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f * scrim.value))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { triggerSmoothDismiss() },
            ),
    ) {
        val showEarphones = maxHeight >= 580.dp
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val dpPx = density.density

        // 1. Fixed, centered recommendation card with smooth intro & outro transform
        RecommendationCard(
            onDismiss = { triggerSmoothDismiss() },
            modifier = Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(
                    top = if (showEarphones) 128.dp else 16.dp,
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
                    translationY = cardTranslateY.value * dpPx
                },
        )

        // 2. Interactive 3D wired earphones hanging from the top via Verlet Y-cable physics
        if (showEarphones) {
            val anchorX = widthPx * 0.49f
            val anchorY = -14f * dpPx
            val cardTop = if (cardBounds != Rect.Zero) cardBounds.top else heightPx * 0.42f

            val trunkLen = (cardTop * 0.34f).coerceIn(85f * dpPx, 190f * dpPx)
            val leftLen = (cardTop * 0.48f).coerceIn(115f * dpPx, 240f * dpPx)
            val rightLen = (cardTop * 0.58f).coerceIn(135f * dpPx, 285f * dpPx)

            val trunkSeg = trunkLen / 4f
            val leftSeg = leftLen / 6f
            val rightSeg = rightLen / 7f

            val restLeftX = widthPx * 0.33f
            val restRightX = widthPx * 0.67f

            // Node layout: 0..4 trunk (4 = Y-splitter), 5..10 left branch (10 = left bud), 11..17 right branch (17 = right bud)
            val nodes = remember(widthPx, heightPx) {
                buildList {
                    for (i in 0..4) {
                        add(CableNode(anchorX, anchorY + i * 5f * dpPx, vy = 9f * dpPx))
                    }
                    for (i in 1..6) {
                        add(
                            CableNode(
                                x = anchorX - i * 11f * dpPx,
                                y = anchorY + 20f * dpPx + i * 5f * dpPx,
                                vx = -2.2f * dpPx,
                                vy = 9f * dpPx,
                            )
                        )
                    }
                    for (i in 1..7) {
                        add(
                            CableNode(
                                x = anchorX + i * 11f * dpPx,
                                y = anchorY + 20f * dpPx + i * 5f * dpPx,
                                vx = 2.4f * dpPx,
                                vy = 9f * dpPx,
                            )
                        )
                    }
                }
            }

            val edges = remember(trunkSeg, leftSeg, rightSeg) {
                buildList {
                    for (i in 0..3) add(CableEdge(i, i + 1, trunkSeg))
                    add(CableEdge(4, 5, leftSeg))
                    for (i in 5..9) add(CableEdge(i, i + 1, leftSeg))
                    add(CableEdge(4, 11, rightSeg))
                    for (i in 11..16) add(CableEdge(i, i + 1, rightSeg))
                }
            }

            var draggedNode by remember { mutableIntStateOf(-1) }
            var dragX by remember { mutableStateOf(0f) }
            var dragY by remember { mutableStateOf(0f) }
            var tick by remember { mutableIntStateOf(0) }

            val trunkPath = remember { Path() }
            val leftPath = remember { Path() }
            val rightPath = remember { Path() }

            LaunchedEffect(nodes, edges) {
                var lastNanos = 0L
                var elapsed = 0f
                val gravity = 2900f * dpPx
                val minBudDist = 62f * dpPx

                while (isActive) {
                    withFrameNanos { nanos ->
                        val rawDt = if (lastNanos == 0L) 0.016f else (nanos - lastNanos) / 1_000_000_000f
                        lastNanos = nanos
                        val dt = rawDt.coerceIn(0.001f, 0.028f)
                        elapsed += dt

                        val damping = if (draggedNode >= 0) 0.93f else 0.978f

                        for (idx in 1 until nodes.size) {
                            if (idx == draggedNode) continue
                            val n = nodes[idx]
                            val vx = (n.x - n.oldX) * damping
                            val vy = (n.y - n.oldY) * damping
                            n.oldX = n.x
                            n.oldY = n.y

                            val wireSpringX = when (idx) {
                                10 -> (restLeftX - n.x) * 18f
                                17 -> (restRightX - n.x) * 18f
                                else -> 0f
                            }

                            val breeze = when {
                                idx == 10 -> sin(elapsed * 2.1f) * 165f * dpPx
                                idx == 17 -> sin(elapsed * 2.5f + 1.4f) * 185f * dpPx
                                idx in 5..9 -> sin(elapsed * 2.1f) * 35f * dpPx
                                idx in 11..16 -> sin(elapsed * 2.5f + 1.4f) * 35f * dpPx
                                else -> sin(elapsed * 1.5f) * 18f * dpPx
                            }
                            n.x += vx + (wireSpringX + breeze) * dt * dt
                            n.y += vy + gravity * dt * dt
                        }

                        // Soft bud-to-bud repulsion
                        val lb = nodes[10]
                        val rb = nodes[17]
                        val bdx = rb.x - lb.x
                        val bdy = rb.y - lb.y
                        val bDist = hypot(bdx, bdy)
                        if (bDist > 0.001f && bDist < minBudDist) {
                            val push = (minBudDist - bDist) * 0.5f / bDist
                            if (draggedNode != 10) {
                                lb.x -= bdx * push
                                lb.y -= bdy * push
                            }
                            if (draggedNode != 17) {
                                rb.x += bdx * push
                                rb.y += bdy * push
                            }
                        }

                        val stretchFactor = if (draggedNode >= 0) 1.35f else 1.02f
                        val iterations = if (draggedNode >= 0) 8 else 12
                        repeat(iterations) {
                            nodes[0].x = anchorX
                            nodes[0].y = anchorY

                            if (draggedNode >= 0) {
                                val dn = nodes[draggedNode]
                                dn.x = dragX
                                dn.y = dragY
                            }

                            for (edge in edges) {
                                val a = nodes[edge.a]
                                val b = nodes[edge.b]
                                val dx = b.x - a.x
                                val dy = b.y - a.y
                                val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
                                val target = if (draggedNode >= 0 && dist > edge.restLength) {
                                    dist.coerceAtMost(edge.restLength * stretchFactor)
                                } else {
                                    edge.restLength
                                }
                                val diff = (target - dist) / dist

                                val aPinned = edge.a == 0 || edge.a == draggedNode
                                val bPinned = edge.b == draggedNode
                                when {
                                    aPinned && !bPinned -> {
                                        b.x += dx * diff
                                        b.y += dy * diff
                                    }
                                    !aPinned && bPinned -> {
                                        a.x -= dx * diff
                                        a.y -= dy * diff
                                    }
                                    !aPinned && !bPinned -> {
                                        val half = diff * 0.5f
                                        a.x -= dx * half
                                        a.y -= dy * half
                                        b.x += dx * half
                                        b.y += dy * half
                                    }
                                }
                            }
                        }

                        tick++
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val exit = earphoneExitProgress.value
                        translationY = -exit * (cardTop + 120f * dpPx)
                        alpha = 1f - exit
                    },
            ) {
                if (tick < 0) return@Canvas

                buildSpline(trunkPath, nodes, 0..4)
                buildSpline(leftPath, nodes, listOf(4, 5, 6, 7, 8, 9, 10))
                buildSpline(rightPath, nodes, listOf(4, 11, 12, 13, 14, 15, 16, 17))

                // 3D glossy white cables
                drawGlossyCable(trunkPath, 4.4.dp.toPx())
                drawGlossyCable(leftPath, 3.3.dp.toPx())
                drawGlossyCable(rightPath, 3.3.dp.toPx())

                // Sleek Y-splitter sleeve
                val split = nodes[4]
                val splitPrev = nodes[3]
                val splitAngle = (atan2((split.x - splitPrev.x).toDouble(), (split.y - splitPrev.y).toDouble()) * -180.0 / PI).toFloat()
                drawYSplitter(Offset(split.x, split.y), splitAngle)

                // Tiny inline mic/volume pill on the right branch
                val micA = nodes[13]
                val micB = nodes[14]
                val micPos = Offset((micA.x + micB.x) * 0.5f, (micA.y + micB.y) * 0.5f)
                val micAngle = (atan2((micB.x - micA.x).toDouble(), (micB.y - micA.y).toDouble()) * -180.0 / PI).toFloat()
                drawInlineMic(micPos, micAngle)

                // Realistic 3D sculpted wired earbuds (left & right)
                val lPrev = nodes[9]
                val lTip = nodes[10]
                val leftAngle = (atan2((lTip.x - lPrev.x).toDouble(), (lTip.y - lPrev.y).toDouble()) * -180.0 / PI).toFloat().coerceIn(-55f, 55f)
                drawRealisticEarbud(
                    stemTop = Offset(lTip.x, lTip.y),
                    angleDeg = leftAngle + 14f,
                    side = 1f,
                )

                val rPrev = nodes[16]
                val rTip = nodes[17]
                val rightAngle = (atan2((rTip.x - rPrev.x).toDouble(), (rTip.y - rPrev.y).toDouble()) * -180.0 / PI).toFloat().coerceIn(-55f, 55f)
                drawRealisticEarbud(
                    stemTop = Offset(rTip.x, rTip.y),
                    angleDeg = rightAngle - 14f,
                    side = -1f,
                )
            }

            // Interactive drag layer on top of the upper earphone zone (does not cover the card's Got It button)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(with(density) { (cardTop + 56f * dpPx).coerceAtLeast(260f * dpPx).toDp() })
                    .align(Alignment.TopCenter)
                    .pointerInput(nodes) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val hitRadius = 88f * dpPx
                                var bestIdx = -1
                                var bestDist = hitRadius

                                for (budIdx in listOf(10, 17)) {
                                    val dHead = hypot(
                                        nodes[budIdx].x - startOffset.x,
                                        (nodes[budIdx].y + 34f * dpPx) - startOffset.y,
                                    )
                                    if (dHead < bestDist) {
                                        bestDist = dHead
                                        bestIdx = budIdx
                                    }
                                }
                                if (bestIdx == -1) {
                                    for (idx in 1 until nodes.size) {
                                        val d = hypot(nodes[idx].x - startOffset.x, nodes[idx].y - startOffset.y)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = idx
                                        }
                                    }
                                }

                                if (bestIdx >= 0) {
                                    isUserDragging = true
                                    draggedNode = bestIdx
                                    dragX = nodes[bestIdx].x
                                    dragY = nodes[bestIdx].y
                                }
                            },
                            onDragEnd = {
                                draggedNode = -1
                                isUserDragging = false
                            },
                            onDragCancel = {
                                draggedNode = -1
                                isUserDragging = false
                            },
                            onDrag = { change, dragAmount ->
                                if (draggedNode >= 0) {
                                    change.consume()
                                    dragX = (dragX + dragAmount.x).coerceIn(24f * dpPx, widthPx - 24f * dpPx)
                                    dragY = (dragY + dragAmount.y).coerceIn(20f * dpPx, heightPx * 0.78f)
                                }
                            },
                        )
                    },
            )
        }
    }
}

private fun buildSpline(path: Path, nodes: List<CableNode>, indices: Iterable<Int>) {
    val list = indices.map { nodes[it] }
    path.reset()
    if (list.isEmpty()) return
    path.moveTo(list[0].x, list[0].y)
    for (i in 1 until list.size - 1) {
        val midX = (list[i].x + list[i + 1].x) * 0.5f
        val midY = (list[i].y + list[i + 1].y) * 0.5f
        path.quadraticTo(list[i].x, list[i].y, midX, midY)
    }
    path.lineTo(list.last().x, list.last().y)
}

private fun DrawScope.drawGlossyCable(path: Path, width: Float) {
    fun stroke(w: Float) = Stroke(width = w, cap = StrokeCap.Round)

    translate(left = 3.5.dp.toPx(), top = 7.dp.toPx()) {
        drawPath(path, Color.Black.copy(alpha = 0.22f), style = stroke(width * 1.6f))
    }
    drawPath(path, Color(0xFFB0B8C5), style = stroke(width))
    translate(left = -width * 0.10f, top = -width * 0.06f) {
        drawPath(path, Color(0xFFEDF1F7), style = stroke(width * 0.78f))
    }
    translate(left = -width * 0.20f, top = -width * 0.10f) {
        drawPath(path, Color.White, style = stroke(width * 0.24f))
    }
}

private fun DrawScope.drawYSplitter(center: Offset, angleDeg: Float) {
    val w = 8.5.dp.toPx()
    val h = 22.dp.toPx()
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    val radius = CornerRadius(w / 2f)

    rotate(degrees = angleDeg, pivot = center) {
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.28f),
            topLeft = topLeft + Offset(2.5.dp.toPx(), 4.dp.toPx()),
            size = Size(w, h),
            cornerRadius = radius,
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFBCC5D3), Color.White, Color(0xFFE5EAF2), Color(0xFF98A3B5)),
                start = Offset(topLeft.x, topLeft.y),
                end = Offset(topLeft.x + w, topLeft.y),
            ),
            topLeft = topLeft,
            size = Size(w, h),
            cornerRadius = radius,
        )
    }
}

private fun DrawScope.drawInlineMic(center: Offset, angleDeg: Float) {
    val w = 6.5.dp.toPx()
    val h = 20.dp.toPx()
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    val radius = CornerRadius(3.dp.toPx())

    rotate(degrees = angleDeg, pivot = center) {
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.25f),
            topLeft = topLeft + Offset(2.dp.toPx(), 3.dp.toPx()),
            size = Size(w, h),
            cornerRadius = radius,
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFCBD2DE), Color.White, Color(0xFFA2ACBD)),
                start = Offset(topLeft.x, topLeft.y),
                end = Offset(topLeft.x + w, topLeft.y),
            ),
            topLeft = topLeft,
            size = Size(w, h),
            cornerRadius = radius,
        )
        drawLine(
            color = Color(0xFF8E99AB),
            start = Offset(center.x - 1.5.dp.toPx(), center.y),
            end = Offset(center.x + 1.5.dp.toPx(), center.y),
            strokeWidth = 0.9.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Draws a sleek, sculpted 3D in-ear wired earbud with a realistic mushroom/bell-shaped
 * soft-silicone ear tip seated flush onto the angled acoustic nozzle.
 * [side] = 1f for left earbud (tip faces right/inward), -1f for right earbud (tip faces left/inward).
 */
private fun DrawScope.drawRealisticEarbud(
    stemTop: Offset,
    angleDeg: Float,
    side: Float,
) {
    val x = stemTop.x
    val y = stemTop.y
    val stemLen = 28.dp.toPx()
    val bodyCenter = Offset(x + side * 4.dp.toPx(), y + stemLen + 7.dp.toPx())

    rotate(degrees = angleDeg, pivot = stemTop) {
        // Soft drop shadow behind entire earbud
        drawOval(
            color = Color.Black.copy(alpha = 0.26f),
            topLeft = Offset(bodyCenter.x - 13.dp.toPx() + 4.dp.toPx(), bodyCenter.y - 9.dp.toPx() + 8.dp.toPx()),
            size = Size(28.dp.toPx(), 22.dp.toPx()),
        )

        // Flexible strain-relief collar where wire meets stem
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFB3BCC9), Color(0xFFF3F6FA), Color(0xFF939EAE)),
                start = Offset(x - 3.dp.toPx(), y),
                end = Offset(x + 3.dp.toPx(), y),
            ),
            topLeft = Offset(x - 2.6.dp.toPx(), y - 3.dp.toPx()),
            size = Size(5.2.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(2.5.dp.toPx()),
        )

        // Metallic silver accent ring at top of stem
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF8C96A6), Color(0xFFF5F7FA), Color(0xFF6E7889)),
                start = Offset(x - 3.6.dp.toPx(), y),
                end = Offset(x + 3.6.dp.toPx(), y),
            ),
            topLeft = Offset(x - 3.4.dp.toPx(), y + 5.dp.toPx()),
            size = Size(6.8.dp.toPx(), 3.2.dp.toPx()),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
        )

        // Glossy cylindrical white stem tapering slightly into acoustic chamber
        val stemPath = Path().apply {
            moveTo(x - 3.2.dp.toPx(), y + 8.dp.toPx())
            lineTo(x + 3.2.dp.toPx(), y + 8.dp.toPx())
            lineTo(x + 5.0.dp.toPx(), y + stemLen + 4.dp.toPx())
            lineTo(x - 4.0.dp.toPx(), y + stemLen + 4.dp.toPx())
            close()
        }
        drawPath(
            path = stemPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFC5CDD9), Color.White, Color(0xFFF0F4FA), Color(0xFF9CA6B8)),
                start = Offset(x - 5.dp.toPx(), y),
                end = Offset(x + 5.dp.toPx(), y),
            ),
        )

        // Angled acoustic nozzle + realistic mushroom-dome rubber ear tip (seated cleanly into housing)
        rotate(degrees = -20f * side, pivot = bodyCenter) {
            val neckStart = bodyCenter.x + side * 6.5.dp.toPx()
            val skirtX = bodyCenter.x + side * 11.5.dp.toPx()
            val tipApexX = bodyCenter.x + side * 19.5.dp.toPx()

            // Subtle recessed acoustic neck bridging housing to rubber skirt
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFDDE3EE), Color(0xFF9BA6B8)),
                    startY = bodyCenter.y - 4.5.dp.toPx(),
                    endY = bodyCenter.y + 4.5.dp.toPx(),
                ),
                topLeft = Offset(
                    if (side > 0f) neckStart else neckStart - 6.dp.toPx(),
                    bodyCenter.y - 4.2.dp.toPx(),
                ),
                size = Size(6.dp.toPx(), 8.4.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )

            // Sculpted bell/mushroom-shaped soft silicone rubber earcup
            val siliconeTip = Path().apply {
                // Start at top flange skirt near the housing
                moveTo(skirtX, bodyCenter.y - 7.8.dp.toPx())
                // Smooth convex dome curving outward to rounded tip apex
                cubicTo(
                    skirtX + side * 4.2.dp.toPx(), bodyCenter.y - 8.2.dp.toPx(),
                    tipApexX, bodyCenter.y - 5.4.dp.toPx(),
                    tipApexX, bodyCenter.y,
                )
                // Lower convex dome curving back to bottom flange skirt
                cubicTo(
                    tipApexX, bodyCenter.y + 5.4.dp.toPx(),
                    skirtX + side * 4.2.dp.toPx(), bodyCenter.y + 8.2.dp.toPx(),
                    skirtX, bodyCenter.y + 7.8.dp.toPx(),
                )
                // Slightly tucked inner rubber rim curving around the nozzle
                quadraticTo(
                    skirtX - side * 1.8.dp.toPx(), bodyCenter.y,
                    skirtX, bodyCenter.y - 7.8.dp.toPx(),
                )
                close()
            }

            // Soft matte-translucent silicone shading
            drawPath(
                path = siliconeTip,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFAFCFF),
                        Color(0xFFE4E9F2),
                        Color(0xFFBDC6D6),
                        Color(0xFF98A3B6),
                    ),
                    center = Offset(skirtX + side * 3.5.dp.toPx(), bodyCenter.y - 3.2.dp.toPx()),
                    radius = 12.5.dp.toPx(),
                ),
            )

            // Soft rim outline for crisp separation against dark backgrounds
            drawPath(
                path = siliconeTip,
                color = Color.White.copy(alpha = 0.25f),
                style = Stroke(width = 0.75.dp.toPx()),
            )

            // Subtle glossy silicone highlight along top dome
            drawOval(
                color = Color.White.copy(alpha = 0.55f),
                topLeft = Offset(
                    if (side > 0f) skirtX + 1.2.dp.toPx() else skirtX - 5.8.dp.toPx(),
                    bodyCenter.y - 6.0.dp.toPx(),
                ),
                size = Size(4.6.dp.toPx(), 2.2.dp.toPx()),
            )

            // Tiny, refined acoustic speaker mesh opening at the very tip edge
            val meshW = 1.9.dp.toPx()
            val meshH = 4.2.dp.toPx()
            drawOval(
                color = Color(0xFF475569).copy(alpha = 0.72f),
                topLeft = Offset(
                    tipApexX - side * 1.2.dp.toPx() - meshW / 2f,
                    bodyCenter.y - meshH / 2f,
                ),
                size = Size(meshW, meshH),
            )
        }

        // Main sculpted glossy acoustic housing
        val bodyW = 21.dp.toPx()
        val bodyH = 17.5.dp.toPx()
        rotate(degrees = 12f * side, pivot = bodyCenter) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White,
                        Color(0xFFEEF2F8),
                        Color(0xFFC7D0DF),
                        Color(0xFF8D98AC),
                    ),
                    center = bodyCenter + Offset(-4.dp.toPx(), -5.dp.toPx()),
                    radius = 16.5.dp.toPx(),
                ),
                topLeft = Offset(bodyCenter.x - bodyW / 2f, bodyCenter.y - bodyH / 2f),
                size = Size(bodyW, bodyH),
            )

            // Crisp glossy specular crescent on upper curve
            drawOval(
                color = Color.White.copy(alpha = 0.78f),
                topLeft = Offset(bodyCenter.x - 5.8.dp.toPx(), bodyCenter.y - 6.2.dp.toPx()),
                size = Size(8.5.dp.toPx(), 3.8.dp.toPx()),
            )

            // Tiny subtle acoustic pressure-vent slit on outer edge
            drawRoundRect(
                color = Color(0xFF3E4759).copy(alpha = 0.65f),
                topLeft = Offset(bodyCenter.x - side * 5.2.dp.toPx() - 1.1.dp.toPx(), bodyCenter.y - 1.5.dp.toPx()),
                size = Size(2.2.dp.toPx(), 5.2.dp.toPx()),
                cornerRadius = CornerRadius(1.1.dp.toPx()),
            )
        }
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
