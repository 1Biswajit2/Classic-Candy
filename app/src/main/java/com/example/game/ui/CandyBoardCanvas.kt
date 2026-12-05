package com.example.game.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.game.model.BoardState
import com.example.game.model.CandyTile
import com.example.game.model.CandyType
import com.example.game.model.GridPosition
import com.example.game.model.SpecialType
import com.example.game.model.VisualEffectEvent
import com.example.game.viewmodel.GameplayUiState
import com.example.ui.theme.BoardFrameInner
import com.example.ui.theme.BoardFrameOuter
import com.example.ui.theme.BoardTileEven
import com.example.ui.theme.BoardTileOdd
import com.example.ui.theme.CandyBlueDeep
import com.example.ui.theme.CandyBlueHighlight
import com.example.ui.theme.CandyBluePrimary
import com.example.ui.theme.CandyGreenDeep
import com.example.ui.theme.CandyGreenHighlight
import com.example.ui.theme.CandyGreenPrimary
import com.example.ui.theme.CandyOrangeDeep
import com.example.ui.theme.CandyOrangeHighlight
import com.example.ui.theme.CandyOrangePrimary
import com.example.ui.theme.CandyPurpleDeep
import com.example.ui.theme.CandyPurpleHighlight
import com.example.ui.theme.CandyPurplePrimary
import com.example.ui.theme.CandyRedDeep
import com.example.ui.theme.CandyRedHighlight
import com.example.ui.theme.CandyRedPrimary
import com.example.ui.theme.CandyYellowDeep
import com.example.ui.theme.CandyYellowHighlight
import com.example.ui.theme.CandyYellowPrimary
import com.example.ui.theme.CaramelGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive 8x8 Match-3 Candy Board rendered on high-performance Compose Canvas.
 * Supports both tap-to-swap and fluid touch-drag gestures, 6 distinct glossy gem shapes,
 * special candy animations (striped, wrapped, rainbow bomb), and particle/beam FX.
 */
@Composable
fun CandyBoardCanvas(
    gameplay: GameplayUiState,
    onTileTapped: (GridPosition) -> Unit,
    onTileSwiped: (GridPosition, GridPosition) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = gameplay.board.size.coerceAtLeast(8)
    val cols = gameplay.board.firstOrNull()?.size?.coerceAtLeast(8) ?: 8

    val infiniteTransition = rememberInfiniteTransition(label = "candy_fx")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    var dragStartPos by remember { mutableStateOf<GridPosition?>(null) }
    var dragAccumulated by remember { mutableStateOf(Offset.Zero) }
    var dragTriggered by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .shadow(16.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(BoardFrameOuter, BoardFrameInner)
                )
            )
            .border(
                width = 3.dp,
                brush = Brush.linearGradient(listOf(CaramelGold, Color(0xFFFF7EB3), CaramelGold)),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(8.dp)
            .testTag("candy_board_canvas")
            .semantics { contentDescription = "8 by 8 Classic Candy match-3 board" }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .pointerInput(gameplay.boardState, gameplay.activeBooster) {
                    detectTapGestures { offset ->
                        if (gameplay.boardState != BoardState.IDLE) return@detectTapGestures
                        val cellW = size.width / cols.toFloat()
                        val cellH = size.height / rows.toFloat()
                        val c = (offset.x / cellW).toInt().coerceIn(0, cols - 1)
                        val r = (offset.y / cellH).toInt().coerceIn(0, rows - 1)
                        onTileTapped(GridPosition(r, c))
                    }
                }
                .pointerInput(gameplay.boardState, gameplay.activeBooster) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (gameplay.boardState != BoardState.IDLE || gameplay.activeBooster != null) {
                                dragStartPos = null
                                return@detectDragGestures
                            }
                            val cellW = size.width / cols.toFloat()
                            val cellH = size.height / rows.toFloat()
                            val c = (offset.x / cellW).toInt().coerceIn(0, cols - 1)
                            val r = (offset.y / cellH).toInt().coerceIn(0, rows - 1)
                            dragStartPos = GridPosition(r, c)
                            dragAccumulated = Offset.Zero
                            dragTriggered = false
                        },
                        onDragEnd = {
                            dragStartPos = null
                            dragTriggered = false
                        },
                        onDragCancel = {
                            dragStartPos = null
                            dragTriggered = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val start = dragStartPos ?: return@detectDragGestures
                            if (dragTriggered) return@detectDragGestures
                            dragAccumulated += dragAmount
                            val threshold = (size.width / cols.toFloat()) * 0.34f
                            if (abs(dragAccumulated.x) > threshold || abs(dragAccumulated.y) > threshold) {
                                val target = if (abs(dragAccumulated.x) > abs(dragAccumulated.y)) {
                                    GridPosition(start.row, start.col + if (dragAccumulated.x > 0) 1 else -1)
                                } else {
                                    GridPosition(start.row + if (dragAccumulated.y > 0) 1 else -1, start.col)
                                }
                                if (target.isWithinBounds(rows, cols)) {
                                    dragTriggered = true
                                    onTileSwiped(start, target)
                                }
                            }
                        }
                    )
                }
        ) {
            val cellW = size.width / cols.toFloat()
            val cellH = size.height / rows.toFloat()

            // 1. Checkerboard translucent frosting cells
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val left = c * cellW
                    val top = r * cellH
                    val cellColor = if ((r + c) % 2 == 0) BoardTileEven else BoardTileOdd
                    drawRoundRect(
                        color = cellColor,
                        topLeft = Offset(left + 2f, top + 2f),
                        size = Size(cellW - 4f, cellH - 4f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )

                    val pos = GridPosition(r, c)
                    if (pos == gameplay.selectedPosition) {
                        drawRoundRect(
                            color = CaramelGold.copy(alpha = 0.38f),
                            topLeft = Offset(left + 2f, top + 2f),
                            size = Size(cellW - 4f, cellH - 4f),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        drawRoundRect(
                            color = CaramelGold,
                            topLeft = Offset(left + 2f, top + 2f),
                            size = Size(cellW - 4f, cellH - 4f),
                            cornerRadius = CornerRadius(10f, 10f),
                            style = Stroke(width = 4f)
                        )
                    } else if (gameplay.hintPair?.first == pos || gameplay.hintPair?.second == pos) {
                        drawRoundRect(
                            color = Color(0xFF5CFFE1).copy(alpha = 0.25f * pulse),
                            topLeft = Offset(left + 2f, top + 2f),
                            size = Size(cellW - 4f, cellH - 4f),
                            cornerRadius = CornerRadius(10f, 10f),
                            style = Stroke(width = 3.5f)
                        )
                    }
                }
            }

            // 2. Draw candies
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val tile = gameplay.board.getOrNull(r)?.getOrNull(c) ?: continue
                    val pos = GridPosition(r, c)
                    val isClearing = pos in gameplay.clearingPositions
                    val isSelected = pos == gameplay.selectedPosition
                    val isHinted = gameplay.hintPair?.first == pos || gameplay.hintPair?.second == pos
                    val scale = when {
                        isClearing -> 1.18f
                        isSelected || isHinted -> pulse
                        else -> 1f
                    }
                    val alpha = if (isClearing) 0.45f else 1f
                    val center = Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                    val radius = min(cellW, cellH) * 0.39f * scale

                    drawCandyTile(
                        tile = tile,
                        center = center,
                        radius = radius,
                        alpha = alpha,
                        pulse = pulse,
                        spinAngle = spinAngle
                    )

                    if (isClearing) {
                        drawSparkleBurst(center, radius * 1.15f, Color.White)
                    }
                }
            }

            // 3. Draw special visual effects (beams, wrapped blasts, rainbow lightning)
            gameplay.activeEffects.forEach { effect ->
                when (effect) {
                    is VisualEffectEvent.RowBeam -> {
                        val y = (effect.row + 0.5f) * cellH
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White, CaramelGold, Color.White, Color.Transparent)
                            ),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = cellH * 0.48f,
                            cap = StrokeCap.Round
                        )
                    }
                    is VisualEffectEvent.ColBeam -> {
                        val x = (effect.col + 0.5f) * cellW
                        drawLine(
                            brush = Brush.verticalGradient(
                                listOf(Color.Transparent, Color.White, CaramelGold, Color.White, Color.Transparent)
                            ),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = cellW * 0.48f,
                            cap = StrokeCap.Round
                        )
                    }
                    is VisualEffectEvent.WrappedBlast -> {
                        val cx = (effect.center.col + 0.5f) * cellW
                        val cy = (effect.center.row + 0.5f) * cellH
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.85f), CaramelGold.copy(alpha = 0.5f), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = cellW * (effect.radius + 0.8f)
                            ),
                            radius = cellW * (effect.radius + 0.8f),
                            center = Offset(cx, cy)
                        )
                    }
                    is VisualEffectEvent.RainbowZap -> {
                        val origin = Offset((effect.origin.col + 0.5f) * cellW, (effect.origin.row + 0.5f) * cellH)
                        effect.targets.take(18).forEachIndexed { idx, target ->
                            val dst = Offset((target.col + 0.5f) * cellW, (target.row + 0.5f) * cellH)
                            val beamColor = RAINBOW_COLORS[idx % RAINBOW_COLORS.size]
                            drawLine(
                                color = beamColor.copy(alpha = 0.85f),
                                start = origin,
                                end = dst,
                                strokeWidth = 5f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

private val RAINBOW_COLORS = listOf(
    CandyRedPrimary,
    CandyOrangePrimary,
    CandyYellowPrimary,
    CandyGreenPrimary,
    CandyBluePrimary,
    CandyPurplePrimary
)

private fun candyColors(type: CandyType): Triple<Color, Color, Color> = when (type) {
    CandyType.RED -> Triple(CandyRedPrimary, CandyRedDeep, CandyRedHighlight)
    CandyType.BLUE -> Triple(CandyBluePrimary, CandyBlueDeep, CandyBlueHighlight)
    CandyType.GREEN -> Triple(CandyGreenPrimary, CandyGreenDeep, CandyGreenHighlight)
    CandyType.YELLOW -> Triple(CandyYellowPrimary, CandyYellowDeep, CandyYellowHighlight)
    CandyType.PURPLE -> Triple(CandyPurplePrimary, CandyPurpleDeep, CandyPurpleHighlight)
    CandyType.ORANGE -> Triple(CandyOrangePrimary, CandyOrangeDeep, CandyOrangeHighlight)
}

private fun DrawScope.drawCandyTile(
    tile: CandyTile,
    center: Offset,
    radius: Float,
    alpha: Float,
    pulse: Float,
    spinAngle: Float
) {
    // Rainbow Bomb has its own signature chocolate sprinkle truffle design
    if (tile.special == SpecialType.RAINBOW_BOMB) {
        drawRainbowBomb(center, radius, alpha, spinAngle)
        return
    }

    val (primary, deep, highlight) = candyColors(tile.type)

    // Wrapped halo behind candy
    if (tile.special == SpecialType.WRAPPED) {
        drawRoundRect(
            brush = Brush.radialGradient(
                listOf(highlight.copy(alpha = 0.78f * alpha), primary.copy(alpha = 0.3f * alpha), Color.Transparent),
                center = center,
                radius = radius * 1.38f
            ),
            topLeft = Offset(center.x - radius * 1.15f, center.y - radius * 1.15f),
            size = Size(radius * 2.3f, radius * 2.3f),
            cornerRadius = CornerRadius(radius * 0.45f, radius * 0.45f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.9f * alpha),
            topLeft = Offset(center.x - radius * 1.06f, center.y - radius * 1.06f),
            size = Size(radius * 2.12f, radius * 2.12f),
            cornerRadius = CornerRadius(radius * 0.36f, radius * 0.36f),
            style = Stroke(width = 3.2f)
        )
    }

    // Soft drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.28f * alpha),
        radius = radius * 0.96f,
        center = Offset(center.x, center.y + radius * 0.14f)
    )

    val fillBrush = Brush.radialGradient(
        colors = listOf(highlight.copy(alpha = alpha), primary.copy(alpha = alpha), deep.copy(alpha = alpha)),
        center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
        radius = radius * 1.45f
    )

    // 6 distinct silhouettes so every candy is instantly recognizable
    when (tile.type) {
        CandyType.RED -> drawHeartGem(center, radius, fillBrush, deep.copy(alpha = alpha))
        CandyType.BLUE -> drawPolygonGem(center, radius * 1.04f, sides = 4, rotationDeg = 0f, fillBrush, deep.copy(alpha = alpha))
        CandyType.GREEN -> {
            drawRoundRect(
                brush = fillBrush,
                topLeft = Offset(center.x - radius * 0.88f, center.y - radius * 0.88f),
                size = Size(radius * 1.76f, radius * 1.76f),
                cornerRadius = CornerRadius(radius * 0.55f, radius * 0.55f)
            )
            drawRoundRect(
                color = deep.copy(alpha = 0.7f * alpha),
                topLeft = Offset(center.x - radius * 0.88f, center.y - radius * 0.88f),
                size = Size(radius * 1.76f, radius * 1.76f),
                cornerRadius = CornerRadius(radius * 0.55f, radius * 0.55f),
                style = Stroke(width = 2.4f)
            )
        }
        CandyType.YELLOW -> drawStarGem(center, radius * 1.08f, fillBrush, deep.copy(alpha = alpha))
        CandyType.PURPLE -> drawPolygonGem(center, radius * 1.02f, sides = 6, rotationDeg = 30f, fillBrush, deep.copy(alpha = alpha))
        CandyType.ORANGE -> {
            drawCircle(brush = fillBrush, radius = radius * 0.94f, center = center)
            drawCircle(color = deep.copy(alpha = 0.65f * alpha), radius = radius * 0.94f, center = center, style = Stroke(width = 2.4f))
        }
    }

    // Specular candy gloss highlight
    drawOval(
        color = Color.White.copy(alpha = 0.62f * alpha),
        topLeft = Offset(center.x - radius * 0.45f, center.y - radius * 0.62f),
        size = Size(radius * 0.62f, radius * 0.30f)
    )

    // Striped candy bands
    when (tile.special) {
        SpecialType.STRIPED_HORIZONTAL -> {
            val stripeOffsets = floatArrayOf(-0.42f, 0f, 0.42f)
            for (dy in stripeOffsets) {
                drawLine(
                    color = Color.White.copy(alpha = 0.92f * alpha),
                    start = Offset(center.x - radius * 0.78f, center.y + radius * dy),
                    end = Offset(center.x + radius * 0.78f, center.y + radius * dy),
                    strokeWidth = radius * 0.21f,
                    cap = StrokeCap.Round
                )
            }
        }
        SpecialType.STRIPED_VERTICAL -> {
            val stripeOffsets = floatArrayOf(-0.42f, 0f, 0.42f)
            for (dx in stripeOffsets) {
                drawLine(
                    color = Color.White.copy(alpha = 0.92f * alpha),
                    start = Offset(center.x + radius * dx, center.y - radius * 0.78f),
                    end = Offset(center.x + radius * dx, center.y + radius * 0.78f),
                    strokeWidth = radius * 0.21f,
                    cap = StrokeCap.Round
                )
            }
        }
        SpecialType.WRAPPED -> {
            drawCircle(
                color = Color.White.copy(alpha = 0.72f * pulse * alpha),
                radius = radius * 0.32f,
                center = center,
                style = Stroke(width = 2.5f)
            )
        }
        else -> Unit
    }
}

private fun DrawScope.drawRainbowBomb(center: Offset, radius: Float, alpha: Float, spinAngle: Float) {
    // Prismatic halo
    drawCircle(
        brush = Brush.sweepGradient(RAINBOW_COLORS + RAINBOW_COLORS.first(), center = center),
        radius = radius * 1.08f,
        center = center,
        alpha = 0.65f * alpha
    )
    // Rich dark cocoa truffle core
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFF7B432E).copy(alpha = alpha), Color(0xFF3A1A12).copy(alpha = alpha)),
            center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
            radius = radius * 1.2f
        ),
        radius = radius * 0.92f,
        center = center
    )
    // Orbiting vibrant rainbow sprinkles
    RAINBOW_COLORS.forEachIndexed { idx, col ->
        val angleRad = Math.toRadians((spinAngle + idx * 60.0))
        val px = center.x + (radius * 0.56f * cos(angleRad)).toFloat()
        val py = center.y + (radius * 0.56f * sin(angleRad)).toFloat()
        drawCircle(color = col.copy(alpha = alpha), radius = radius * 0.17f, center = Offset(px, py))
        drawCircle(color = Color.White.copy(alpha = 0.75f * alpha), radius = radius * 0.06f, center = Offset(px - 2f, py - 2f))
    }
    // Center bright star sparkle
    drawCircle(color = Color.White.copy(alpha = 0.9f * alpha), radius = radius * 0.18f, center = center)
}

private fun DrawScope.drawHeartGem(center: Offset, r: Float, brush: Brush, borderColor: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + r * 0.92f)
        cubicTo(
            center.x - r * 1.15f, center.y + r * 0.22f,
            center.x - r * 0.95f, center.y - r * 0.98f,
            center.x, center.y - r * 0.34f
        )
        cubicTo(
            center.x + r * 0.95f, center.y - r * 0.98f,
            center.x + r * 1.15f, center.y + r * 0.22f,
            center.x, center.y + r * 0.92f
        )
        close()
    }
    drawPath(path, brush = brush)
    drawPath(path, color = borderColor.copy(alpha = 0.65f), style = Stroke(width = 2.4f))
}

private fun DrawScope.drawPolygonGem(
    center: Offset,
    r: Float,
    sides: Int,
    rotationDeg: Float,
    brush: Brush,
    borderColor: Color
) {
    val path = Path()
    for (i in 0 until sides) {
        val angle = Math.toRadians((rotationDeg + i * (360.0 / sides)) - 90.0)
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, brush = brush)
    drawPath(path, color = borderColor.copy(alpha = 0.65f), style = Stroke(width = 2.4f))
}

private fun DrawScope.drawStarGem(center: Offset, r: Float, brush: Brush, borderColor: Color) {
    val path = Path()
    val points = 5
    val innerR = r * 0.50f
    for (i in 0 until points * 2) {
        val radius = if (i % 2 == 0) r else innerR
        val angle = (i * PI / points) - PI / 2.0
        val x = center.x + (radius * cos(angle)).toFloat()
        val y = center.y + (radius * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, brush = brush)
    drawPath(path, color = borderColor.copy(alpha = 0.65f), style = Stroke(width = 2.4f))
}

private fun DrawScope.drawSparkleBurst(center: Offset, radius: Float, color: Color) {
    for (i in 0 until 8) {
        val rad = i * (PI / 4.0)
        val end = Offset(center.x + (radius * cos(rad)).toFloat(), center.y + (radius * sin(rad)).toFloat())
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = center,
            end = end,
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}
