package com.example.chinesecheckers.game

import kotlin.math.abs

object StarBoard {

    val DIRECTIONS = listOf(
        HexCoord(1, 0),
        HexCoord(-1, 0),
        HexCoord(0, 1),
        HexCoord(0, -1),
        HexCoord(1, -1),
        HexCoord(-1, 1)
    )

    val ALL_HOLES: List<HexCoord> by lazy {
        buildList {
            for (r in -8..8) {
                for (q in -8..8) {
                    val c = HexCoord(q, r)
                    if (isValidHole(c)) {
                        add(c)
                    }
                }
            }
        }
    }

    val HOLE_SET: Set<HexCoord> by lazy { ALL_HOLES.toHashSet() }

    private val CORNER_HOLES: Map<Int, List<HexCoord>> by lazy {
        (0..5).associateWith { corner ->
            ALL_HOLES.filter { cornerOfHole(it) == corner }
        }
    }

    val CORNER_TIPS: Map<Int, HexCoord> = mapOf(
        0 to HexCoord(4, -8),   // Top (RED)
        1 to HexCoord(8, -4),   // Top-Right (BLUE)
        2 to HexCoord(4, 4),    // Bottom-Right (GREEN)
        3 to HexCoord(-4, 8),   // Bottom (YELLOW)
        4 to HexCoord(-8, 4),   // Bottom-Left (ORANGE)
        5 to HexCoord(-4, -4)   // Top-Left (PURPLE)
    )

    fun isValidHole(c: HexCoord): Boolean {
        val aq = abs(c.q)
        val ar = abs(c.r)
        val aS = abs(c.s)
        val inCount = (if (aq <= 4) 1 else 0) +
            (if (ar <= 4) 1 else 0) +
            (if (aS <= 4) 1 else 0)
        return inCount >= 2 && maxOf(aq, ar, aS) <= 8
    }

    fun cornerOfHole(c: HexCoord): Int? = when {
        c.r < -4 -> 0
        c.q > 4 -> 1
        c.s < -4 -> 2
        c.r > 4 -> 3
        c.q < -4 -> 4
        c.s > 4 -> 5
        else -> null
    }

    fun holesForCorner(cornerIndex: Int): List<HexCoord> =
        CORNER_HOLES[cornerIndex].orEmpty()

    fun activeColorsForCount(playerCount: Int): List<PlayerColor> = when (playerCount) {
        2 -> listOf(PlayerColor.RED, PlayerColor.YELLOW)
        3 -> listOf(PlayerColor.RED, PlayerColor.GREEN, PlayerColor.ORANGE)
        4 -> listOf(PlayerColor.BLUE, PlayerColor.GREEN, PlayerColor.ORANGE, PlayerColor.PURPLE)
        else -> PlayerColor.entries.toList()
    }

    fun createInitialBoard(activeColors: List<PlayerColor>): Map<HexCoord, PlayerColor> {
        val board = HashMap<HexCoord, PlayerColor>(activeColors.size * 10)
        for (color in activeColors) {
            for (hole in holesForCorner(color.cornerIndex)) {
                board[hole] = color
            }
        }
        return board
    }

    fun hasPlayerWon(board: Map<HexCoord, PlayerColor>, color: PlayerColor): Boolean {
        val targetHoles = holesForCorner(color.oppositeCorner())
        return targetHoles.isNotEmpty() && targetHoles.all { board[it] == color }
    }

    fun hexDistance(a: HexCoord, b: HexCoord): Int =
        (abs(a.q - b.q) + abs(a.r - b.r) + abs(a.s - b.s)) / 2
}
