package com.example.chinesecheckers.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.chinesecheckers.game.HexCoord
import com.example.chinesecheckers.game.PlayerColor
import com.example.chinesecheckers.game.StarBoard
import com.example.chinesecheckers.game.ValidMove
import com.example.chinesecheckers.ui.theme.HoleDimple
import com.example.chinesecheckers.ui.theme.WarmWoodDark
import com.example.chinesecheckers.ui.theme.WarmWoodLight
import com.example.chinesecheckers.ui.theme.WoodRim
import com.example.chinesecheckers.ui.theme.toComposeColor
import com.example.chinesecheckers.ui.theme.toLightHighlight
import kotlin.math.hypot
import kotlin.math.sin

private const val SQRT3_HALF = 0.8660254f

@Composable
fun StarBoardCanvas(
    board: Map<HexCoord, PlayerColor>,
    currentTurnColor: PlayerColor?,
    selectedMarble: HexCoord?,
    validMoves: List<ValidMove>,
    lastMovedCoord: HexCoord?,
    activeAnimation: ActiveAnimation?,
    onHoleTap: (HexCoord) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val validDestinationSet = remember(validMoves) { validMoves.map { it.to }.toSet() }

    fun hexToScreen(coord: HexCoord, sizePx: Float): Offset {
        val unit = sizePx / 16.2f
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val x = (coord.q + coord.r * 0.5f) * unit
        val y = (coord.r * SQRT3_HALF) * unit
        return Offset(cx + x, cy + y)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(WarmWoodLight, WarmWoodDark)
                )
            )
            .border(4.dp, WoodRim, CircleShape)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    val sizePx = canvasSize.width.toFloat()
                    if (sizePx <= 0f) return@detectTapGestures
                    val hitRadius = (sizePx / 16.2f) * 0.48f
                    var bestHole: HexCoord? = null
                    var bestDist = Float.MAX_VALUE
                    for (hole in StarBoard.ALL_HOLES) {
                        val pos = hexToScreen(hole, sizePx)
                        val d = hypot(tap.x - pos.x, tap.y - pos.y)
                        if (d <= hitRadius && d < bestDist) {
                            bestDist = d
                            bestHole = hole
                        }
                    }
                    if (bestHole != null) {
                        onHoleTap(bestHole)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sizePx = size.width
            val unit = sizePx / 16.2f
            val holeRadius = unit * 0.34f
            val marbleRadius = unit * 0.38f

            // Subtle 6-pointed star decorative polygon behind holes
            drawStarOutline(sizePx, unit)

            // Draw all 121 hole dimples + corner tints
            for (hole in StarBoard.ALL_HOLES) {
                val center = hexToScreen(hole, sizePx)
                val corner = StarBoard.cornerOfHole(hole)
                val tintColor = if (corner != null) {
                    PlayerColor.entries[corner].toComposeColor().copy(alpha = 0.16f)
                } else {
                    Color.Transparent
                }

                if (tintColor != Color.Transparent) {
                    drawCircle(
                        color = tintColor,
                        radius = holeRadius * 1.18f,
                        center = center
                    )
                }

                drawCircle(
                    color = HoleDimple.copy(alpha = 0.55f),
                    radius = holeRadius,
                    center = center
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.18f),
                    radius = holeRadius,
                    center = center,
                    style = Stroke(width = 1.2f)
                )
            }

            // Draw glowing destination markers for selected marble
            for (dest in validDestinationSet) {
                val center = hexToScreen(dest, sizePx)
                drawCircle(
                    color = Color(0xFF00E5FF).copy(alpha = 0.32f),
                    radius = marbleRadius * 1.22f,
                    center = center
                )
                drawCircle(
                    color = Color(0xFF00B8D4),
                    radius = holeRadius * 0.88f,
                    center = center,
                    style = Stroke(width = 2.6f)
                )
            }

            // Draw placed marbles
            for ((coord, color) in board) {
                val center = hexToScreen(coord, sizePx)
                val isCurrentTurn = (color == currentTurnColor)
                val isSelected = (coord == selectedMarble)
                val isLastMoved = (coord == lastMovedCoord)

                if (isLastMoved) {
                    drawCircle(
                        color = Color(0xFFFFD54F).copy(alpha = 0.55f),
                        radius = marbleRadius * 1.28f,
                        center = center
                    )
                }
                if (isSelected) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = marbleRadius * 1.25f,
                        center = center,
                        style = Stroke(width = 3.2f)
                    )
                } else if (isCurrentTurn) {
                    drawCircle(
                        color = color.toComposeColor().copy(alpha = 0.35f),
                        radius = marbleRadius * 1.16f,
                        center = center,
                        style = Stroke(width = 1.8f)
                    )
                }

                drawGlossyMarble(center, marbleRadius, color)
            }

            // Draw hopping animated marble
            if (activeAnimation != null && activeAnimation.path.size >= 2) {
                val idx = activeAnimation.stepIndex.coerceIn(0, activeAnimation.path.size - 2)
                val fromPos = hexToScreen(activeAnimation.path[idx], sizePx)
                val toPos = hexToScreen(activeAnimation.path[idx + 1], sizePx)
                val t = activeAnimation.progress.coerceIn(0f, 1f)
                val arcLift = sin(t * Math.PI).toFloat() * (unit * 0.42f)
                val interp = Offset(
                    x = fromPos.x + (toPos.x - fromPos.x) * t,
                    y = fromPos.y + (toPos.y - fromPos.y) * t - arcLift
                )
                drawGlossyMarble(interp, marbleRadius * 1.08f, activeAnimation.color)
            }
        }
    }
}

private fun DrawScope.drawStarOutline(sizePx: Float, unit: Float) {
    val tips = listOf(
        HexCoord(4, -8),
        HexCoord(4, -4),
        HexCoord(8, -4),
        HexCoord(4, 0),
        HexCoord(4, 4),
        HexCoord(0, 4),
        HexCoord(-4, 8),
        HexCoord(-4, 4),
        HexCoord(-8, 4),
        HexCoord(-4, 0),
        HexCoord(-4, -4),
        HexCoord(0, -4)
    )
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val path = Path()
    tips.forEachIndexed { index, c ->
        val x = cx + (c.q + c.r * 0.5f) * unit
        val y = cy + (c.r * SQRT3_HALF) * unit
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(
        path = path,
        color = WoodRim.copy(alpha = 0.28f),
        style = Stroke(width = 2.4f)
    )
}

private fun DrawScope.drawGlossyMarble(
    center: Offset,
    radius: Float,
    color: PlayerColor
) {
    // Drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.30f),
        radius = radius,
        center = Offset(center.x + radius * 0.14f, center.y + radius * 0.18f)
    )

    // Base glossy radial gradient
    val base = color.toComposeColor()
    val highlight = color.toLightHighlight()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(highlight, base, base.copy(alpha = 0.85f)),
            center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
            radius = radius * 1.35f
        ),
        radius = radius,
        center = center
    )

    // Crisp specular shine dot
    drawCircle(
        color = Color.White.copy(alpha = 0.62f),
        radius = radius * 0.24f,
        center = Offset(center.x - radius * 0.32f, center.y - radius * 0.32f)
    )
}
