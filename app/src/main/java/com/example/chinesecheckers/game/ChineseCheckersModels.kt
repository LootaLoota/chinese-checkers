package com.example.chinesecheckers.game

enum class PlayerColor(
    val displayName: String,
    val cornerIndex: Int
) {
    RED("Red", 0),
    BLUE("Blue", 1),
    GREEN("Green", 2),
    YELLOW("Yellow", 3),
    ORANGE("Orange", 4),
    PURPLE("Purple", 5);

    fun oppositeCorner(): Int = (cornerIndex + 3) % 6
}

enum class AiDifficulty(val displayName: String) {
    EASY("Easy"),
    MEDIUM("Medium")
}

enum class SeatType {
    HUMAN,
    AI
}

enum class GameMode {
    PASS_AND_PLAY,
    VS_AI,
    BLUETOOTH_HOST,
    BLUETOOTH_GUEST
}

data class HexCoord(val q: Int, val r: Int) {
    val s: Int get() = -q - r

    operator fun plus(other: HexCoord): HexCoord = HexCoord(q + other.q, r + other.r)
    operator fun times(scale: Int): HexCoord = HexCoord(q * scale, r * scale)
}

data class PlayerSlot(
    val color: PlayerColor,
    val seatType: SeatType,
    val name: String,
    val peerId: String? = null,
    val isReady: Boolean = true,
    val finishRank: Int? = null
)

data class ValidMove(
    val from: HexCoord,
    val to: HexCoord,
    val path: List<HexCoord>, // [from, hop1, hop2, ..., to]
    val isJump: Boolean
)
