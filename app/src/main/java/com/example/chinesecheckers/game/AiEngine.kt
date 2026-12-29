package com.example.chinesecheckers.game

import kotlin.math.abs
import kotlin.random.Random

object AiEngine {

    fun chooseMove(
        board: Map<HexCoord, PlayerColor>,
        aiColor: PlayerColor,
        difficulty: AiDifficulty
    ): ValidMove? {
        val myMarbles = board.entries
            .filter { it.value == aiColor }
            .map { it.key }

        if (myMarbles.isEmpty()) return null

        val targetCorner = aiColor.oppositeCorner()
        val targetTip = StarBoard.CORNER_TIPS.getValue(targetCorner)
        val homeTip = StarBoard.CORNER_TIPS.getValue(aiColor.cornerIndex)

        val allMoves = ArrayList<ValidMove>()
        for (marble in myMarbles) {
            allMoves.addAll(MoveEngine.getValidMoves(board, marble))
        }
        if (allMoves.isEmpty()) return null

        val scored = allMoves.map { move ->
            val score = scoreMove(move, targetCorner, targetTip, homeTip, difficulty)
            move to score
        }.sortedByDescending { it.second }

        return when (difficulty) {
            AiDifficulty.EASY -> {
                val topPool = scored.take(minOf(4, scored.size))
                topPool[Random.nextInt(topPool.size)].first
            }
            AiDifficulty.MEDIUM -> {
                scored.first().first
            }
        }
    }

    private fun scoreMove(
        move: ValidMove,
        targetCorner: Int,
        targetTip: HexCoord,
        homeTip: HexCoord,
        difficulty: AiDifficulty
    ): Double {
        val distBefore = StarBoard.hexDistance(move.from, targetTip)
        val distAfter = StarBoard.hexDistance(move.to, targetTip)
        val progress = (distBefore - distAfter).toDouble()

        val wasInTarget = StarBoard.cornerOfHole(move.from) == targetCorner
        val nowInTarget = StarBoard.cornerOfHole(move.to) == targetCorner

        var score = progress * 100.0

        // Prefer advancing trailing marbles so none are left behind
        val homeDist = StarBoard.hexDistance(move.from, homeTip)
        if (progress > 0) {
            score += (16 - homeDist) * 1.8
        }

        // Encourage entering the destination triangle and staying deep inside
        if (!wasInTarget && nowInTarget) {
            score += 45.0
        } else if (wasInTarget && !nowInTarget) {
            score -= 120.0
        }

        // Slight preference for staying near the center axis between homeTip and targetTip
        val axisOffsetBefore = axisDeviation(move.from, homeTip, targetTip)
        val axisOffsetAfter = axisDeviation(move.to, homeTip, targetTip)
        score += (axisOffsetBefore - axisOffsetAfter) * 4.0

        // Bonus for multi-hop jumps that make forward progress
        if (move.isJump && progress > 0) {
            score += (move.path.size - 1) * 3.0
        }

        if (difficulty == AiDifficulty.EASY) {
            score += Random.nextDouble(-15.0, 15.0)
        } else {
            score += Random.nextDouble(-0.5, 0.5)
        }

        return score
    }

    private fun axisDeviation(p: HexCoord, a: HexCoord, b: HexCoord): Double {
        val ax = a.q + a.r * 0.5
        val ay = a.r * 0.8660254
        val bx = b.q + b.r * 0.5
        val by = b.r * 0.8660254
        val px = p.q + p.r * 0.5
        val py = p.r * 0.8660254
        val dx = bx - ax
        val dy = by - ay
        val len = kotlin.math.hypot(dx, dy)
        if (len == 0.0) return 0.0
        return abs((px - ax) * dy - (py - ay) * dx) / len
    }
}
