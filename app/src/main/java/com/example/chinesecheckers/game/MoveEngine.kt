package com.example.chinesecheckers.game

object MoveEngine {

    fun getValidMoves(
        board: Map<HexCoord, PlayerColor>,
        from: HexCoord
    ): List<ValidMove> {
        if (!StarBoard.isValidHole(from) || !board.containsKey(from)) {
            return emptyList()
        }

        val results = ArrayList<ValidMove>()

        // 1. Single adjacent steps
        for (dir in StarBoard.DIRECTIONS) {
            val next = from + dir
            if (StarBoard.HOLE_SET.contains(next) && !board.containsKey(next)) {
                results.add(
                    ValidMove(
                        from = from,
                        to = next,
                        path = listOf(from, next),
                        isJump = false
                    )
                )
            }
        }

        // 2. Chain jumps via BFS (multi-hop over occupied adjacent marbles)
        val visited = HashSet<HexCoord>().apply { add(from) }
        val parent = HashMap<HexCoord, HexCoord>()
        val queue = ArrayDeque<HexCoord>().apply { add(from) }

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (dir in StarBoard.DIRECTIONS) {
                val mid = current + dir
                val land = current + (dir * 2)
                if (StarBoard.HOLE_SET.contains(mid) &&
                    StarBoard.HOLE_SET.contains(land) &&
                    board.containsKey(mid) &&
                    !board.containsKey(land) &&
                    visited.add(land)
                ) {
                    parent[land] = current
                    queue.addLast(land)
                }
            }
        }

        for (dest in visited) {
            if (dest == from) continue
            val path = reconstructPath(from, dest, parent)
            results.add(
                ValidMove(
                    from = from,
                    to = dest,
                    path = path,
                    isJump = true
                )
            )
        }

        return results
    }

    private fun reconstructPath(
        start: HexCoord,
        dest: HexCoord,
        parent: Map<HexCoord, HexCoord>
    ): List<HexCoord> {
        val reversed = ArrayList<HexCoord>()
        var cur: HexCoord? = dest
        while (cur != null) {
            reversed.add(cur)
            if (cur == start) break
            cur = parent[cur]
        }
        reversed.reverse()
        return reversed
    }
}
