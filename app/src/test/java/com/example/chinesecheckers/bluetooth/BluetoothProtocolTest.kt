package com.example.chinesecheckers.bluetooth

import com.example.chinesecheckers.game.HexCoord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BluetoothProtocolTest {

    @Test
    fun encodeAndDecode_moveCommandRoundTrip() {
        val msg = CcMessage.MoveCommand(
            colorName = "RED",
            path = listOf(HexCoord(1, -5), HexCoord(1, -3), HexCoord(3, -3))
        )
        val encoded = BluetoothProtocol.encode(msg)
        val decoded = BluetoothProtocol.decode(encoded)
        assertEquals(msg, decoded)
    }

    @Test
    fun encodeAndDecode_lobbyStateRoundTrip() {
        val msg = CcMessage.LobbyState(
            playerCount = 4,
            slots = listOf(
                LobbySlotDto("BLUE", "HUMAN", "Pixel 8", null, true),
                LobbySlotDto("GREEN", "HUMAN", "Pixel 7", "guest_1", true),
                LobbySlotDto("ORANGE", "AI", "Bot 1", null, true),
                LobbySlotDto("PURPLE", "AI", "Bot 2", null, true)
            )
        )
        val encoded = BluetoothProtocol.encode(msg)
        val decoded = BluetoothProtocol.decode(encoded)
        assertEquals(msg, decoded)
    }

    @Test
    fun decode_invalidJsonReturnsNull() {
        assertNull(BluetoothProtocol.decode("not json"))
    }
}
