package com.example.chinesecheckers.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveEngineTest {

    @Test
    fun starBoard_hasExactly121Holes() {
        assertEquals(121, StarBoard.ALL_HOLES.size)
        for (corner in 0..5) {
            assertEquals(10, StarBoard.holesForCorner(corner).size)
        }
    }

    @Test
    fun moveEngine_supportsChainJump() {
        val board = mutableMapOf(
            HexCoord(0, 0) to PlayerColor.RED,
            HexCoord(1, 0) to PlayerColor.BLUE,
            HexCoord(3, 0) to PlayerColor.GREEN
        )
        val moves = MoveEngine.getValidMoves(board, HexCoord(0, 0))
        val chainJump = moves.firstOrNull { it.to == HexCoord(4, 0) }
        assertTrue(chainJump != null)
        assertEquals(listOf(HexCoord(0, 0), HexCoord(2, 0), HexCoord(4, 0)), chainJump!!.path)
    }

    @Test
    fun winDetection_detectsAll10InOppositeTriangle() {
        val board = mutableMapOf<HexCoord, PlayerColor>()
        for (hole in StarBoard.holesForCorner(PlayerColor.RED.oppositeCorner())) {
            board[hole] = PlayerColor.RED
        }
        assertTrue(StarBoard.hasPlayerWon(board, PlayerColor.RED))
    }
}
